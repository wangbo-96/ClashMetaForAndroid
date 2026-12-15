package com.github.kr328.clash.design.compose.screen.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.glass.LiquidDropletTrack
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.glass.rememberLiquidDropletState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 单 Activity 导航架构下的 4 页签主壳（Home / Proxy / Profiles / Settings）与底部悬浮液态玻璃导航栏：
 * - 复用根容器静止壁纸层（`LocalWallBackdrop`）与全局 Layer 3 模态/Toast 宿主，绝不双层嵌套壁纸或弹窗宿主；
 * - 仅将 4 页签 `HorizontalPager` 录制到局部 `pagerBackdrop`，使同级 [LiquidFloatingBottomNavBar] 通过
 *   `rememberCombinedBackdrop(wallBackdrop, pagerBackdrop)` 实时折射底层壁纸与 4 页签动态像素，杜绝自采样递归；
 * - 禁用外层 `HorizontalPager` 手势滑动以防与代理策略组横划冲突，`beyondViewportPageCount = 3` 保活 4 页签滚动状态。
 */
@Composable
fun MainShellScreen(
    state: MainUiState,
    proxyTab: @Composable () -> Unit,
    profilesTab: @Composable () -> Unit,
    settingsTab: @Composable () -> Unit,
    onHomeRequest: (MainHomeRequest) -> Unit,
    onTabSelect: (MainTab) -> Unit,
    onTabReselect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(
        initialPage = state.currentTab.ordinal,
        pageCount = { MainTab.entries.size },
    )

    LaunchedEffect(state.currentTab, state.tabSelectionToken) {
        val target = state.currentTab.ordinal
        if (pagerState.currentPage != target) {
            if (state.tabTransitionSmooth) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    val predictiveProgress = remember { Animatable(0f) }
    var predictiveFromLeft by remember { mutableStateOf(true) }
    var lastSnapResetToken by remember { mutableIntStateOf(state.predictiveBack.snapResetToken) }

    LaunchedEffect(state.predictiveBack) {
        val pb = state.predictiveBack
        if (pb.snapResetToken != lastSnapResetToken) {
            lastSnapResetToken = pb.snapResetToken
            predictiveProgress.snapTo(0f)
            return@LaunchedEffect
        }
        if (pb.active) {
            predictiveFromLeft = pb.fromLeftEdge
            predictiveProgress.snapTo(pb.progress.coerceIn(0f, 1f))
        } else if (predictiveProgress.value > 0f) {
            predictiveProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = 180,
                    easing = LinearOutSlowInEasing,
                ),
            )
        }
    }

    val density = LocalDensity.current
    val maxShiftPx = with(density) { 24.dp.toPx() }
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val pagerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val bottomNavBackdrop: Backdrop = if (pagerBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, pagerBackdrop)
    } else {
        emptyBackdrop()
    }

    Box(modifier = modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            beyondViewportPageCount = 3,
            key = { page -> page },
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (pagerBackdrop != null) {
                        Modifier.layerBackdrop(pagerBackdrop)
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    val p = predictiveProgress.value
                    if (p > 0.0001f) {
                        val scale = 1f - 0.07f * p
                        scaleX = scale
                        scaleY = scale
                        translationX = (if (predictiveFromLeft) 1f else -1f) * maxShiftPx * p
                        alpha = 1f - 0.10f * p
                    }
                },
        ) { page ->
            when (page) {
                MainTab.Home.ordinal -> HomeTabScreen(
                    state = state,
                    onRequest = onHomeRequest,
                    modifier = Modifier.fillMaxSize(),
                )
                MainTab.Proxy.ordinal -> Box(modifier = Modifier.fillMaxSize()) {
                    proxyTab()
                }
                MainTab.Profiles.ordinal -> Box(modifier = Modifier.fillMaxSize()) {
                    profilesTab()
                }
                MainTab.Settings.ordinal -> Box(modifier = Modifier.fillMaxSize()) {
                    settingsTab()
                }
            }
        }

        LiquidFloatingBottomNavBar(
            selectedTab = state.currentTab,
            onTabSelect = onTabSelect,
            onTabReselect = onTabReselect,
            backdrop = bottomNavBackdrop,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/**
 * 底部常驻悬浮液态玻璃胶囊导航栏（4 页签：首页 / 代理 / 配置 / 设置）：
 * - 外壳通过 `clashLiquidGlass(backdrop = backdrop, spec = LiquidGlassSpecs.ClearLiquidBar)`
 *   呈现无模糊纯透亮液态玻璃，实时光学折射底层 4 页签页面内容与壁纸；
 * - 内部挂载 [LiquidDropletTrack] 提供三段三次贝塞尔液滴滚滑、按住横向拖拽切页、嵌套透镜放大折射、
 *   以及线框/实心双态 iOS 图标与主题色平滑插值。
 */
@Composable
fun LiquidFloatingBottomNavBar(
    selectedTab: MainTab,
    onTabSelect: (MainTab) -> Unit,
    onTabReselect: (MainTab) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val labels = listOf(
        stringResource(R.string.home),
        stringResource(R.string.proxy),
        stringResource(R.string.profile),
        stringResource(R.string.settings),
    )
    val outlineIcons = remember {
        intArrayOf(
            R.drawable.ic_nav_home_outline,
            R.drawable.ic_nav_proxy_outline,
            R.drawable.ic_nav_profiles_outline,
            R.drawable.ic_nav_settings_outline,
        )
    }
    val filledIcons = remember {
        intArrayOf(
            R.drawable.ic_nav_home_filled,
            R.drawable.ic_nav_proxy_filled,
            R.drawable.ic_nav_profiles_filled,
            R.drawable.ic_nav_settings_filled,
        )
    }

    val dropletState = rememberLiquidDropletState(
        restInsetVertical = 6.dp,
        maxCornerRadius = 20.dp,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clashLiquidGlass(
                    shape = ContinuousRoundedCornerShape(24.dp),
                    backdrop = backdrop,
                    spec = LiquidGlassSpecs.ClearLiquidBar,
                ),
        ) {
            LiquidDropletTrack(
                itemCount = MainTab.entries.size,
                selectedIndex = selectedTab.ordinal,
                onSelect = { index ->
                    onTabSelect(MainTab.entries[index])
                },
                onReselect = { index ->
                    onTabReselect(MainTab.entries[index])
                },
                modifier = Modifier.fillMaxSize(),
                state = dropletState,
                emphasized = false,
                horizontalPadding = 6.dp,
                backdrop = backdrop,
                enableNestedLensRefraction = true,
                itemContentDescriptions = { idx -> labels[idx] },
            ) { index, proximity, swell ->
                val filled = proximity >= 0.5f
                val inactiveItemColor = colors.textSecondary.copy(alpha = 0.68f)
                val itemColor = lerp(inactiveItemColor, colors.textPrimary, proximity)
                val iconScale = 1f + proximity * (0.06f + 0.08f * swell)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(
                            if (filled) filledIcons[index] else outlineIcons[index]
                        ),
                        contentDescription = null,
                        tint = itemColor,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = labels[index],
                        color = itemColor,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (filled) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
