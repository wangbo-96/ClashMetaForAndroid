package com.github.kr328.clash.design.compose.screen.main

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.annotation.RequiresApi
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.min

private val BottomNavBarHeight = 64.dp
private val BottomNavBarHorizontalMargin = 20.dp
private val BottomNavBarMinBottomMargin = 20.dp
private val BottomNavBarGestureGap = 12.dp
private val BottomNavBarInnerPadding = 6.dp
private val BottomNavBarMinCornerRadius = 24.dp
private val BottomNavBarMaxCornerRadius = BottomNavBarHeight / 2
private val BottomNavBarExtraBreathing = 18.dp

/**
 * 主壳底部悬浮胶囊导航栏默认底部安全留白（64dp 胶囊 + 20dp 保底外边距 + 18dp 视觉呼吸间距）。
 */
val MainBottomNavBarClearance: Dp =
    BottomNavBarHeight + BottomNavBarMinBottomMargin + BottomNavBarExtraBreathing

/**
 * 主壳悬浮底栏实测底部留白高度（不含系统导航栏 inset），供内嵌页签替代硬编码 96.dp。
 */
val LocalMainBottomBarClearance: ProvidableCompositionLocal<Dp> =
    compositionLocalOf { MainBottomNavBarClearance }

/**
 * 单 Activity 导航架构下的 4 页签主壳（Home / Proxy / Profiles / Settings）与底部悬浮液态玻璃导航栏：
 * - 复用根容器静止壁纸层（`LocalWallBackdrop`）与全局 Layer 3 模态/Toast 宿主，绝不双层嵌套壁纸或弹窗宿主；
 * - 仅将 4 页签 `HorizontalPager` 录制到局部 `pagerBackdrop`，使同级 [LiquidFloatingBottomNavBar] 通过
 *   `rememberCombinedBackdrop(wallBackdrop, pagerBackdrop)` 实时折射底层壁纸与 4 页签动态像素，杜绝自采样递归；
 * - 使用 `beyondViewportPageCount = 1` 降低冷启动同时预组合全部 4 页签的开销，同时保持相邻页签切换顺滑；
 * - 预见式返回进度通过 [predictiveBackController] 直接在 `graphicsLayer` 阶段读取，零整壳重组。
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
    trafficFlow: StateFlow<HomeTrafficSnapshot>? = null,
    predictiveBackController: TabPredictiveBackController? = null,
) {
    val pagerState = rememberPagerState(
        initialPage = state.currentTab.ordinal,
        pageCount = { MainTab.entries.size },
    )

    LaunchedEffect(state.currentTab, state.tabSelectionToken) {
        val target = state.currentTab.ordinal
        if (pagerState.currentPage != target) {
            // 跨多页跳转时直接落位，避免滑过中间页签产生短暂闪动与额外组合
            if (state.tabTransitionSmooth && abs(target - pagerState.currentPage) <= 1) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    // 解耦式 60-120Hz 预见式返回驱动：拖拽期间仅 graphicsLayer 读取快照，取消时使用可打断回弹动画
    val cancelReboundProgress = remember { Animatable(0f) }
    LaunchedEffect(predictiveBackController) {
        val ctrl = predictiveBackController ?: return@LaunchedEffect
        var lastSnapToken = ctrl.snapResetToken
        var lastCancelToken = ctrl.cancelToken
        snapshotFlow { Triple(ctrl.active, ctrl.snapResetToken, ctrl.cancelToken) }
            .collectLatest { (active, snapToken, cancelToken) ->
                if (snapToken != lastSnapToken) {
                    lastSnapToken = snapToken
                    lastCancelToken = cancelToken
                    cancelReboundProgress.snapTo(0f)
                    return@collectLatest
                }
                if (active) {
                    if (cancelReboundProgress.value != 0f) {
                        cancelReboundProgress.snapTo(0f)
                    }
                    return@collectLatest
                }
                if (cancelToken != lastCancelToken) {
                    lastCancelToken = cancelToken
                    val startP = ctrl.cancelStartProgress
                    if (startP > 0.001f) {
                        cancelReboundProgress.snapTo(startP)
                        cancelReboundProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = 180,
                                easing = LinearOutSlowInEasing,
                            ),
                        )
                    } else {
                        cancelReboundProgress.snapTo(0f)
                    }
                }
            }
    }

    // 兼容旧调用方（未传入 predictiveBackController 时回落读取 state.predictiveBack）
    val legacyPredictiveProgress = remember { Animatable(0f) }
    var legacyPredictiveFromLeft by remember { mutableStateOf(true) }
    var lastLegacySnapResetToken by remember { mutableIntStateOf(state.predictiveBack.snapResetToken) }
    LaunchedEffect(predictiveBackController == null, state.predictiveBack) {
        if (predictiveBackController != null) return@LaunchedEffect
        val pb = state.predictiveBack
        if (pb.snapResetToken != lastLegacySnapResetToken) {
            lastLegacySnapResetToken = pb.snapResetToken
            legacyPredictiveProgress.snapTo(0f)
            return@LaunchedEffect
        }
        if (pb.active) {
            legacyPredictiveFromLeft = pb.fromLeftEdge
            legacyPredictiveProgress.snapTo(pb.progress.coerceIn(0f, 1f))
        } else if (legacyPredictiveProgress.value > 0f) {
            legacyPredictiveProgress.animateTo(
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

    val navBarBottomDp = with(density) {
        WindowInsets.navigationBars.getBottom(density).toDp()
    }
    val extraBottomPadding = resolveBottomNavExtraPadding(navBarBottomDp)
    var measuredBarHeightDp by remember { mutableStateOf(BottomNavBarHeight) }
    val measuredBottomClearance = measuredBarHeightDp + extraBottomPadding + BottomNavBarExtraBreathing

    CompositionLocalProvider(LocalMainBottomBarClearance provides measuredBottomClearance) {
        Box(modifier = modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = false,
                beyondViewportPageCount = 1,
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
                        val p = if (predictiveBackController != null) {
                            if (predictiveBackController.active) {
                                predictiveBackController.progress
                            } else {
                                cancelReboundProgress.value
                            }
                        } else {
                            legacyPredictiveProgress.value
                        }
                        if (p > 0.0001f) {
                            val fromLeft = predictiveBackController?.fromLeftEdge ?: legacyPredictiveFromLeft
                            val scale = 1f - 0.07f * p
                            scaleX = scale
                            scaleY = scale
                            translationX = (if (fromLeft) 1f else -1f) * maxShiftPx * p
                            alpha = 1f - 0.10f * p
                        }
                    },
            ) { page ->
                when (page) {
                    MainTab.Home.ordinal -> HomeTabScreen(
                        state = state,
                        onRequest = onHomeRequest,
                        trafficFlow = trafficFlow,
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
                onBarHeightMeasured = { barHeightPx ->
                    if (barHeightPx > 0) {
                        val barDp = with(density) { barHeightPx.toDp() }
                        if (barDp != measuredBarHeightDp) {
                            measuredBarHeightDp = barDp
                        }
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * 底部常驻悬浮液态玻璃胶囊导航栏（4 页签：首页 / 代理 / 配置 / 设置）：
 * - 外壳通过 `clashLiquidGlass(backdrop = backdrop, spec = LiquidGlassSpecs.ClearLiquidBar)`
 *   呈现无模糊纯透亮液态玻璃，实时光学折射底层 4 页签页面内容与壁纸；
 * - 平板与横屏宽屏下自动限制最大宽度为 `440.dp` 并水平居中，避免按钮过度拉伸；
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
    onBarHeightMeasured: ((Int) -> Unit)? = null,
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

    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
    val navBarBottomDp = with(density) { navBarBottomPx.toDp() }
    val extraBottomPadding = resolveBottomNavExtraPadding(navBarBottomDp)
    val barCornerRadius = rememberBottomNavBarCornerRadius(navBarBottomPx = navBarBottomPx)
    val innerCornerRadius = (barCornerRadius - BottomNavBarInnerPadding).coerceAtLeast(12.dp)
    val barShape = remember(barCornerRadius) {
        ContinuousRoundedCornerShape(barCornerRadius)
    }

    // 三层同心圆角：底栏随 Android 12+ 物理屏幕圆角自适应（24dp-32dp），内层选中液滴同步减 6dp 间距保持同心
    val dropletState = rememberLiquidDropletState(
        restInsetVertical = BottomNavBarInnerPadding,
        maxCornerRadius = innerCornerRadius,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding()
            .padding(horizontal = BottomNavBarHorizontalMargin)
            .padding(bottom = extraBottomPadding),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .height(BottomNavBarHeight)
                .onSizeChanged { size ->
                    onBarHeightMeasured?.invoke(size.height)
                }
                .clashLiquidGlass(
                    shape = barShape,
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
                horizontalPadding = BottomNavBarInnerPadding,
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

/**
 * 计算叠加在 `navigationBarsPadding()` 之上的底部外边距：
 * - 隐藏手势提示线（`navBarBottom == 0dp`）时保底 `20dp`，与左右 `20dp` 外边距严格对称，避免底角顶撞屏幕黑边；
 * - 显示手势小白条或三键导航栏时在系统栏上方保留 `12dp` 呼吸空隙，既不遮挡系统栏也不浮得过高。
 */
private fun resolveBottomNavExtraPadding(navBarBottom: Dp): Dp {
    return (BottomNavBarMinBottomMargin - navBarBottom).coerceAtLeast(BottomNavBarGestureGap)
}

private data class BottomCornerRadiusSample(
    val hasWindowInsets: Boolean,
    val windowBottomRadiusPx: Int,
    val displayBottomRadiusPx: Int,
)

/**
 * 读取 Android 12+ 屏幕底部物理圆角并计算与屏幕同心的底栏外框圆角半径：
 * - 窗口底角贴合屏幕大圆角（如小米 17 Pro Max 等大 R 角旗舰）时，按 `屏幕圆角 - 20dp 外边距`
 *   在 `24dp-32dp` 内自适应，大 R 角设备自然推满至 `32dp` 全胶囊；
 * - 屏幕本身有圆角但当前窗口底角未贴合屏幕（如分屏上半屏、悬浮小窗）时，自动收回到 `24dp` 苹果连续圆角；
 * - Android 11 及以下或系统未上报圆角时，手机端默认 `32dp` 全胶囊，平板大屏默认 `24dp` 连续圆角。
 */
@Composable
private fun rememberBottomNavBarCornerRadius(navBarBottomPx: Int): Dp {
    val configuration = LocalConfiguration.current
    val defaultRadius = if (configuration.screenWidthDp < 600) {
        BottomNavBarMaxCornerRadius
    } else {
        BottomNavBarMinCornerRadius
    }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return defaultRadius
    }

    val view = LocalView.current
    val density = LocalDensity.current
    var cornerSample by remember(view) {
        mutableStateOf(readBottomCornerRadiusSamplePx(view))
    }

    DisposableEffect(view) {
        fun refresh() {
            val next = readBottomCornerRadiusSamplePx(view)
            if (next != cornerSample) {
                cornerSample = next
            }
        }

        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                refresh()
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            refresh()
        }

        view.addOnAttachStateChangeListener(attachListener)
        view.addOnLayoutChangeListener(layoutListener)
        refresh()
        onDispose {
            view.removeOnAttachStateChangeListener(attachListener)
            view.removeOnLayoutChangeListener(layoutListener)
        }
    }

    // 旋屏、分屏尺寸切换或手势提示线显隐变化时重读一次窗口圆角
    LaunchedEffect(view, configuration, navBarBottomPx) {
        val next = readBottomCornerRadiusSamplePx(view)
        if (next != cornerSample) {
            cornerSample = next
        }
    }

    if (!cornerSample.hasWindowInsets) {
        return defaultRadius
    }

    if (cornerSample.windowBottomRadiusPx > 0) {
        val screenCornerDp = with(density) { cornerSample.windowBottomRadiusPx.toDp() }
        return (screenCornerDp - BottomNavBarHorizontalMargin).coerceIn(
            BottomNavBarMinCornerRadius,
            BottomNavBarMaxCornerRadius,
        )
    }

    if (cornerSample.displayBottomRadiusPx > 0) {
        return BottomNavBarMinCornerRadius
    }

    return defaultRadius
}

@RequiresApi(Build.VERSION_CODES.S)
private fun readBottomCornerRadiusSamplePx(view: View): BottomCornerRadiusSample {
    val insets = view.rootWindowInsets
    val windowBottomPx = if (insets != null) {
        minPositiveCornerRadius(
            insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0,
            insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0,
        )
    } else {
        0
    }

    val display = view.display
    val displayBottomPx = if (display != null) {
        minPositiveCornerRadius(
            display.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0,
            display.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0,
        )
    } else {
        0
    }

    return BottomCornerRadiusSample(
        hasWindowInsets = insets != null,
        windowBottomRadiusPx = windowBottomPx,
        displayBottomRadiusPx = displayBottomPx,
    )
}

private fun minPositiveCornerRadius(leftPx: Int, rightPx: Int): Int {
    return when {
        leftPx > 0 && rightPx > 0 -> min(leftPx, rightPx)
        leftPx > 0 -> leftPx
        rightPx > 0 -> rightPx
        else -> 0
    }
}
