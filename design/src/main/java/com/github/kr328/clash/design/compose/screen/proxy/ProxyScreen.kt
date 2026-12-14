package com.github.kr328.clash.design.compose.screen.proxy

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.AppBackground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val OfflinePillShape = RoundedCornerShape(10.dp)
private val HeaderButtonSize = 36.dp
private val EmbeddedBottomClearance = 96.dp
private val HeaderToolbarHeight = 56.dp
private val HeaderExtraTabHeight = 48.dp

/**
 * 可复用的 Compose “代理策略组与节点” 页面入口（供 `ProxyDesign` 桥接与 Phase 6 `NavHost` 直接调用）：
 * - 策略组列表为空时展示空态文案；有分组时渲染内部 `HorizontalPager` + 单/双/三列 `LazyVerticalGrid`；
 * - 顶部悬浮标题栏、离线胶囊、圆形液态玻璃测速/更多按钮、分段策略组液态胶囊栏及右上角菜单采样
 *   `rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)`，杜绝自采样递归并保障 120Hz 滚动；
 * - 节点卡片严格使用零离屏绘制的 [ProxyNodeCard]（无逐项 AGSL `lens`）。
 */
@Composable
fun ProxyScreen(
    state: ProxyUiState,
    actions: ProxyScreenActions,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val background = LocalAppBackground.current
    val themePalette = LocalLiquidPalette.current
    val glassTier = LocalGlassRenderTier.current
    val wallBackdrop = LocalWallBackdrop.current
    val layoutDirection = LocalLayoutDirection.current

    val usesRealtimeBackdrop = glassTier.usesRealtimeBackdrop
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val chromeBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        emptyBackdrop()
    }

    val chromePalette = remember(background, isNight, themePalette) {
        if (background.isCustomVisual) {
            themePalette
        } else {
            LiquidGlassPalette.from(AppBackground.PureMinimal, isNight)
        }
    }
    val headerButtonSpec = remember(isNight) {
        LiquidGlassSpecs.FloatingButton.copy(
            blurRadius = 18.dp,
            refractionHeight = 10.dp,
            refractionAmount = 20.dp,
            shadowRadius = 10.dp,
            shadowAlpha = if (isNight) 0.14f else 0.08f,
        )
    }
    val offlinePillSpec = remember(isNight) {
        LiquidGlassSpecs.FloatingButton.copy(
            blurRadius = 14.dp,
            refractionHeight = 6.dp,
            refractionAmount = 12.dp,
            shadowRadius = 0.dp,
            shadowAlpha = 0f,
        )
    }

    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val safeStart = safePadding.calculateStartPadding(layoutDirection)
    val safeEnd = safePadding.calculateEndPadding(layoutDirection)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var menuExpanded by remember(state.rebindGeneration) { mutableStateOf(false) }
    var localScrollToTopToken by remember { mutableIntStateOf(0) }
    val effectiveScrollToTopToken = state.scrollToTopToken + localScrollToTopToken

    val hasGroups = state.groupNames.isNotEmpty()

    key(state.rebindGeneration) {
        val safeInitialPage = if (hasGroups) {
            state.initialGroupIndex.coerceIn(0, state.groupNames.lastIndex)
        } else {
            0
        }
        val pagerState = rememberPagerState(
            initialPage = safeInitialPage,
            pageCount = { state.groupNames.size },
        )

        val pageAtTopMap = remember { mutableStateMapOf<Int, Boolean>() }
        val pageAtBottomMap = remember { mutableStateMapOf<Int, Boolean>() }

        LaunchedEffect(pagerState.settledPage, state.groupNames) {
            val settled = pagerState.settledPage
            val name = state.groupNames.getOrNull(settled)
            if (name != null) {
                actions.onGroupSelected(settled, name)
            }
        }

        val currentPageIndex = if (hasGroups) {
            pagerState.currentPage.coerceIn(0, state.groupNames.lastIndex)
        } else {
            0
        }
        val currentPageState = state.pages.getOrNull(currentPageIndex)
        val currentPageUrlTesting = currentPageState?.urlTesting == true
        val currentPageAtTop = pageAtTopMap[currentPageIndex] ?: true
        val currentPageAtBottom = pageAtBottomMap[currentPageIndex] ?: false
        val showScrolledScrim by remember(hasGroups, currentPageAtTop) {
            derivedStateOf { hasGroups && !currentPageAtTop }
        }
        val scrolledScrimAlpha by animateFloatAsState(
            targetValue = if (showScrolledScrim) 1f else 0f,
            animationSpec = tween(durationMillis = 180),
            label = "proxy_header_scrim_alpha",
        )

        Box(modifier = modifier.fillMaxSize()) {
            // Layer 1（屏幕局部）：策略组 HorizontalPager 节点网格，录制至 localScrollBackdrop 供上方顶栏/胶囊/菜单实时折射
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (localScrollBackdrop != null) {
                            Modifier.layerBackdrop(localScrollBackdrop)
                        } else {
                            Modifier
                        }
                    ),
            ) {
                if (!hasGroups) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.proxy_empty_tips),
                            color = colors.textSecondary,
                            fontSize = 15.sp,
                        )
                    }
                } else {
                    val columnCount = state.proxyLine.coerceIn(1, 3)
                    val listTopPadding = statusBarTop + HeaderToolbarHeight + HeaderExtraTabHeight
                    val listBottomPadding = navBarBottom + if (state.embeddedInMain) {
                        EmbeddedBottomClearance
                    } else {
                        88.dp
                    }

                    HorizontalPager(
                        state = pagerState,
                        key = { index -> "${state.rebindGeneration}_${index}_${state.groupNames[index]}" },
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        val page = state.pages.getOrNull(pageIndex)
                        val gridState = rememberLazyGridState()

                        val isAtTop by remember(gridState) {
                            derivedStateOf {
                                gridState.firstVisibleItemIndex == 0 &&
                                    gridState.firstVisibleItemScrollOffset == 0
                            }
                        }
                        val isAtBottom by remember(gridState) {
                            derivedStateOf {
                                val layoutInfo = gridState.layoutInfo
                                val total = layoutInfo.totalItemsCount
                                if (total == 0) {
                                    false
                                } else {
                                    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()
                                    lastVisible != null &&
                                        lastVisible.index >= total - 1 &&
                                        !gridState.canScrollForward &&
                                        gridState.canScrollBackward
                                }
                            }
                        }

                        LaunchedEffect(pageIndex, isAtTop) {
                            pageAtTopMap[pageIndex] = isAtTop
                        }
                        LaunchedEffect(pageIndex, isAtBottom) {
                            pageAtBottomMap[pageIndex] = isAtBottom
                        }

                        LaunchedEffect(effectiveScrollToTopToken) {
                            if (effectiveScrollToTopToken > 0 && pageIndex == pagerState.currentPage) {
                                if (gridState.layoutInfo.totalItemsCount > 0) {
                                    gridState.animateScrollToItem(0)
                                }
                            }
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            state = gridState,
                            contentPadding = PaddingValues(
                                start = safeStart + 16.dp,
                                end = safeEnd + 16.dp,
                                top = listTopPadding,
                                bottom = listBottomPadding,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            val nodes = page?.nodes.orEmpty()
                            val pageSelectable = page?.selectable == true
                            items(
                                items = nodes,
                                key = { it.stableKey },
                                contentType = { "proxy_node" },
                            ) { node ->
                                ProxyNodeCard(
                                    node = node,
                                    proxyLine = columnCount,
                                    selectable = pageSelectable,
                                    onClick = {
                                        actions.onSelectNode(pageIndex, node.name)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Layer 2（屏幕局部 Chrome）：悬浮顶部栏 + 液态分段策略组胶囊栏
            val headerScrimBase = if (isNight) {
                colors.windowBackground.copy(alpha = 0.72f * scrolledScrimAlpha)
            } else {
                colors.windowBackground.copy(alpha = 0.68f * scrolledScrimAlpha)
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to headerScrimBase,
                            0.78f to headerScrimBase.copy(alpha = headerScrimBase.alpha * 0.72f),
                            1f to Color.Transparent,
                        )
                    )
                    .statusBarsPadding()
                    .padding(start = safeStart, end = safeEnd),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HeaderToolbarHeight)
                        .padding(
                            start = if (state.embeddedInMain) 20.dp else 16.dp,
                            end = 20.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!state.embeddedInMain) {
                        ProxyCircleGlassButton(
                            iconRes = R.drawable.ic_baseline_arrow_back,
                            contentDescription = stringResource(R.string.close),
                            iconTint = colors.textPrimary,
                            backdrop = chromeBackdrop,
                            palette = chromePalette,
                            spec = headerButtonSpec,
                            onClick = actions.onBackClick,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    Text(
                        text = stringResource(R.string.proxy),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (state.isOfflineMode) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clashLiquidGlass(
                                    shape = OfflinePillShape,
                                    backdrop = chromeBackdrop,
                                    palette = chromePalette,
                                    spec = offlinePillSpec,
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.offline),
                                color = colors.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (hasGroups) {
                        val flashTint = if (isNight) colors.textPrimary else colors.primary
                        ProxyUrlTestCircleButton(
                            testing = currentPageUrlTesting,
                            tint = flashTint,
                            backdrop = chromeBackdrop,
                            palette = chromePalette,
                            spec = headerButtonSpec,
                            onClick = { actions.onUrlTest(currentPageIndex) },
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    ProxyCircleGlassButton(
                        iconRes = R.drawable.ic_baseline_more_vert,
                        contentDescription = stringResource(R.string.more),
                        iconTint = colors.textPrimary,
                        backdrop = chromeBackdrop,
                        palette = chromePalette,
                        spec = headerButtonSpec,
                        onClick = { menuExpanded = !menuExpanded },
                    )
                }

                if (hasGroups) {
                    LiquidGlassGroupTabBar(
                        titles = state.groupNames,
                        pagerState = pagerState,
                        backdrop = chromeBackdrop,
                        onTabReselected = { localScrollToTopToken++ },
                        modifier = Modifier.padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 2.dp,
                            bottom = 8.dp,
                        ),
                    )
                }
            }

            // 独立 ProxyActivity 入口右下角快捷测速 FAB（嵌入主壳时由顶栏按钮承接，避免遮挡悬浮底栏）
            if (!state.embeddedInMain && hasGroups) {
                val showFab = !currentPageAtBottom && !pagerState.isScrollInProgress && !currentPageUrlTesting
                AnimatedVisibility(
                    visible = showFab,
                    enter = fadeIn(tween(140)) + scaleIn(
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
                        initialScale = 0.82f,
                    ),
                    exit = fadeOut(tween(120)) + scaleOut(
                        animationSpec = tween(120),
                        targetScale = 0.82f,
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = safeEnd + 16.dp, bottom = 16.dp),
                ) {
                    FloatingActionButton(
                        onClick = { actions.onUrlTest(currentPageIndex) },
                        shape = CircleShape,
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_flash_on),
                            contentDescription = stringResource(R.string.delay_test),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            // 右上角液态玻璃悬浮菜单（树内渲染，实时采样 chromeBackdrop）
            ProxyMenuOverlay(
                expanded = menuExpanded,
                excludeNotSelectable = state.excludeNotSelectable,
                overrideMode = state.overrideMode,
                proxyLine = state.proxyLine,
                proxySort = state.proxySort,
                backdrop = chromeBackdrop,
                onDismiss = { menuExpanded = false },
                onToggleExcludeNotSelectable = actions.onToggleExcludeNotSelectable,
                onSelectOverrideMode = actions.onSelectOverrideMode,
                onSelectProxyLine = actions.onSelectProxyLine,
                onSelectProxySort = actions.onSelectProxySort,
                modifier = Modifier.padding(start = safeStart, end = safeEnd),
            )
        }
    }
}

@Composable
private fun ProxyCircleGlassButton(
    iconRes: Int,
    contentDescription: String,
    iconTint: Color,
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: com.github.kr328.clash.design.compose.glass.LiquidGlassSpec,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "proxy_circle_btn_scale",
    )

    Box(
        modifier = Modifier
            .size(HeaderButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clashLiquidGlass(
                shape = CircleShape,
                backdrop = backdrop,
                palette = palette,
                spec = spec,
            )
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ProxyUrlTestCircleButton(
    testing: Boolean,
    tint: Color,
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: com.github.kr328.clash.design.compose.glass.LiquidGlassSpec,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !testing) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "proxy_url_test_btn_scale",
    )

    Box(
        modifier = Modifier
            .size(HeaderButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clashLiquidGlass(
                shape = CircleShape,
                backdrop = backdrop,
                palette = palette,
                spec = spec,
            )
            .clip(CircleShape)
            .clickable(
                enabled = !testing,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = testing,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.75f))
                    .togetherWith(fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.75f))
            },
            label = "proxy_url_test_content",
        ) { isTesting ->
            if (isTesting) {
                CircularProgressIndicator(
                    color = tint,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_flash_on),
                    contentDescription = stringResource(R.string.delay_test),
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
