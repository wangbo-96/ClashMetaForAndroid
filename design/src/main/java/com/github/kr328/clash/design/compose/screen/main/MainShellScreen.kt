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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.github.kr328.clash.design.MainDesign
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidModalHost
import com.github.kr328.clash.design.compose.components.LiquidModalHostState
import com.github.kr328.clash.design.compose.components.LiquidToastHost
import com.github.kr328.clash.design.compose.components.LiquidToastHostState
import com.github.kr328.clash.design.compose.glass.LiquidBackdropContainer
import com.github.kr328.clash.design.compose.glass.LiquidDropletTrack
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.glass.rememberLiquidDropletState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop

/**
 * 单树 4 页签主壳（Home / Proxy / Profiles / Settings）与底部悬浮液态玻璃导航栏：
 * - Layer 0：全局壁纸层（`wallBackdrop`），在预见式返回手势期间保持静止稳定；
 * - Layer 1：4 页签 `HorizontalPager`（禁用外层横向滑动防与代理页策略组手势冲突，`beyondViewportPageCount = 3`
 *   保活全部 4 页签滚动位置），整体包入 `contentBackdrop`；
 * - Layer 2/3：底部悬浮液态玻璃胶囊导航栏（实时折射 4 页签动态像素 + 内层透镜滚珠）、全局模态弹窗与悬浮 Toast。
 */
@Composable
fun MainShellScreen(
    state: MainUiState,
    proxyTab: @Composable () -> Unit,
    profilesTab: @Composable () -> Unit,
    settingsTab: @Composable () -> Unit,
    onHomeRequest: (MainDesign.Request) -> Unit,
    onTabSelect: (MainDesign.MainTab) -> Unit,
    onTabReselect: (MainDesign.MainTab) -> Unit,
    modalHostState: LiquidModalHostState,
    toastHostState: LiquidToastHostState,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(
        initialPage = state.currentTab.ordinal,
        pageCount = { MainDesign.MainTab.entries.size },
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

    LiquidBackdropContainer(
        modifier = modifier,
        frostedForTextPage = false,
        overlay = {
            LiquidFloatingBottomNavBar(
                selectedTab = state.currentTab,
                onTabSelect = onTabSelect,
                onTabReselect = onTabReselect,
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            // 模态弹窗与 Toast 位于底栏之上，避免弹窗内操作触发提示条被遮罩压住
            LiquidModalHost(hostState = modalHostState)
            LiquidToastHost(
                hostState = toastHostState,
                bottomOffset = 92.dp,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        },
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            beyondViewportPageCount = 3,
            key = { page -> page },
            modifier = Modifier
                .fillMaxSize()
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
                MainDesign.MainTab.Home.ordinal -> HomeTabScreen(
                    state = state,
                    onRequest = onHomeRequest,
                    modifier = Modifier.fillMaxSize(),
                )
                MainDesign.MainTab.Proxy.ordinal -> Box(modifier = Modifier.fillMaxSize()) {
                    proxyTab()
                }
                MainDesign.MainTab.Profiles.ordinal -> Box(modifier = Modifier.fillMaxSize()) {
                    profilesTab()
                }
                MainDesign.MainTab.Settings.ordinal -> Box(modifier = Modifier.fillMaxSize()) {
                    settingsTab()
                }
            }
        }
    }
}

/**
 * 底部常驻悬浮液态玻璃胶囊导航栏（4 页签：首页 / 代理 / 配置 / 设置）：
 * - 外壳通过 `clashLiquidGlass(backdrop = LocalContentBackdrop.current, spec = LiquidGlassSpecs.ChromeBar)`
 *   实时折射底层 4 页签页面内容与壁纸（含默认主题在内始终保持液态玻璃通透质感）；
 * - 内部挂载 [LiquidDropletTrack] 提供三段三次贝塞尔液滴滚滑、按住横向拖拽切页、嵌套透镜放大折射、
 *   以及线框/实心双态 iOS 图标与主题色平滑插值。
 */
@Composable
fun LiquidFloatingBottomNavBar(
    selectedTab: MainDesign.MainTab,
    onTabSelect: (MainDesign.MainTab) -> Unit,
    onTabReselect: (MainDesign.MainTab) -> Unit,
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
                    shape = RoundedCornerShape(24.dp),
                    backdrop = LocalContentBackdrop.current,
                    spec = LiquidGlassSpecs.ChromeBar,
                ),
        ) {
            LiquidDropletTrack(
                itemCount = MainDesign.MainTab.entries.size,
                selectedIndex = selectedTab.ordinal,
                onSelect = { index ->
                    onTabSelect(MainDesign.MainTab.entries[index])
                },
                onReselect = { index ->
                    onTabReselect(MainDesign.MainTab.entries[index])
                },
                modifier = Modifier.fillMaxSize(),
                state = dropletState,
                emphasized = false,
                horizontalPadding = 6.dp,
                enableNestedLensRefraction = true,
                itemContentDescriptions = { idx -> labels[idx] },
            ) { index, proximity, swell ->
                val filled = proximity >= 0.5f
                val itemColor = lerp(colors.textSecondary, colors.primary, proximity)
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
