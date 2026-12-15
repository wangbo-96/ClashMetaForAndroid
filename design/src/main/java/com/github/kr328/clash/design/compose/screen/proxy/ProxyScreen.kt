package com.github.kr328.clash.design.compose.screen.proxy

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidAlertResult
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.glass.ContinuousCapsuleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.screen.main.LocalMainBottomBarClearance
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.ui.ToastDuration
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlin.math.abs

private val OfflinePillShape = ContinuousRoundedCornerShape(10.dp)
private val HeaderButtonSize = 36.dp
private val HeaderToolbarHeight = 56.dp
private val HeaderSearchBarHeight = 50.dp
private val HeaderExtraTabHeight = 54.dp

/**
 * 可复用的 Compose “代理策略组与节点” 页面入口：
 * - 策略组列表为空时展示居中液态玻璃空态卡与直达操作按钮；有分组时渲染内部 `HorizontalPager` + 1/2/3 列网格；
 * - 顶部悬浮栏提供节点折叠搜索框、定位当前选中节点、可取消延迟测试与右上角液态玻璃悬浮菜单；
 * - 所有顶栏圆形按钮均满足 48dp 最小触控热区与 D-Pad 焦点环；
 * - 节点卡片使用零离屏绘制的 [ProxyNodeCard]，支持超时/未测速区分、不可选组轻提示与长按详情弹窗。
 */
@Composable
fun ProxyScreen(
    state: ProxyUiState,
    actions: ProxyScreenActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val modalHostState = LocalLiquidModalHostState.current
    val toastHostState = LocalLiquidToastHostState.current
    val coroutineScope = rememberCoroutineScope()
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val themePalette = LocalLiquidPalette.current
    val glassTier = LocalGlassRenderTier.current
    val wallBackdrop = LocalWallBackdrop.current
    val layoutDirection = LocalLayoutDirection.current
    val bottomBarClearance = LocalMainBottomBarClearance.current

    val usesRealtimeBackdrop = glassTier.usesRealtimeBackdrop
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val chromeBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        emptyBackdrop()
    }

    val chromePalette = themePalette
    val headerButtonSpec = remember(isNight) {
        LiquidGlassSpecs.FloatingButton.copy(
            refractionHeight = 11.dp,
            refractionAmount = 24.dp,
            shadowRadius = 10.dp,
            shadowAlpha = if (isNight) 0.14f else 0.08f,
        )
    }
    val offlinePillSpec = remember(isNight) {
        LiquidGlassSpecs.FloatingButton.copy(
            refractionHeight = 8.dp,
            refractionAmount = 16.dp,
            shadowRadius = 0.dp,
            shadowAlpha = 0f,
        )
    }
    val searchBarSpec = remember(isNight) {
        LiquidGlassSpecs.ClearLiquidBar.copy(
            refractionHeight = 10.dp,
            refractionAmount = 20.dp,
            shadowRadius = 8.dp,
            shadowAlpha = if (isNight) 0.14f else 0.06f,
        )
    }

    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val safeStart = safePadding.calculateStartPadding(layoutDirection)
    val safeEnd = safePadding.calculateEndPadding(layoutDirection)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var menuExpanded by remember(state.rebindGeneration) { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var localScrollToTopToken by remember { mutableIntStateOf(0) }
    var locateSelectedToken by remember { mutableIntStateOf(0) }
    var lastHandledTargetToken by remember { mutableIntStateOf(0) }
    val effectiveScrollToTopToken = state.scrollToTopToken + localScrollToTopToken

    val hasGroups = state.groupNames.isNotEmpty()
    val effectiveSearchExpanded = hasGroups && searchExpanded
    val animatedSearchBarHeight by animateDpAsState(
        targetValue = if (effectiveSearchExpanded) HeaderSearchBarHeight else 0.dp,
        animationSpec = tween(durationMillis = 180),
        label = "proxy_search_bar_height",
    )

    BackHandler(enabled = effectiveSearchExpanded) {
        searchExpanded = false
        searchQuery = ""
    }

    val groupSummaries = remember(state.pages) {
        state.pages.map { page ->
            page.selectedNodeName?.takeIf { it.isNotBlank() }
                ?: page.nodes.firstOrNull { it.selected }?.title
        }
    }

    fun showNodeDetailDialog(node: ProxyNodeUiModel, groupTested: Boolean) {
        val delayLabel = when {
            node.hasValidDelay -> "${node.delayMs} ms"
            groupTested && node.isTestableLeaf -> context.getString(R.string.proxy_delay_timeout)
            else -> context.getString(R.string.proxy_delay_untested)
        }
        val typeLabel = node.proxyType.ifBlank { node.subtitle }
        coroutineScope.launch {
            val result = modalHostState.showAlert(
                title = context.getString(R.string.proxy_node_detail_title),
                message = context.getString(
                    R.string.proxy_node_detail_message,
                    node.name,
                    typeLabel,
                    delayLabel,
                ),
                confirmLabel = context.getString(R.string.proxy_copy_node_name),
                dismissLabel = context.getString(R.string.close),
                cancellable = true,
            )
            if (result == LiquidAlertResult.Confirmed) {
                context.getSystemService<ClipboardManager>()?.setPrimaryClip(
                    ClipData.newPlainText("proxy_node", node.name)
                )
                toastHostState.enqueue(
                    message = context.getString(R.string.copied),
                    duration = ToastDuration.Short,
                )
            }
        }
    }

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

        // 响应首页“当前节点”卡片或外部指定策略组跳转请求
        LaunchedEffect(state.targetGroupToken, state.groupNames) {
            val targetName = state.targetGroupName ?: return@LaunchedEffect
            if (state.targetGroupToken <= lastHandledTargetToken) return@LaunchedEffect
            val targetIndex = state.groupNames.indexOf(targetName)
            if (targetIndex >= 0) {
                lastHandledTargetToken = state.targetGroupToken
                if (abs(targetIndex - pagerState.currentPage) > 1) {
                    pagerState.scrollToPage(targetIndex)
                } else {
                    pagerState.animateScrollToPage(targetIndex)
                }
            }
        }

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
                    val emptyTopClearance = statusBarTop + HeaderToolbarHeight
                    val emptyBottomClearance = navBarBottom + if (state.embeddedInMain) {
                        bottomBarClearance
                    } else {
                        24.dp
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = safeStart + 24.dp,
                                end = safeEnd + 24.dp,
                                top = emptyTopClearance,
                                bottom = emptyBottomClearance,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidGlassCard(
                            shape = ContinuousRoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                LiquidIconBadge(
                                    painter = painterResource(R.drawable.ic_baseline_apps),
                                    contentDescription = null,
                                    size = 44.dp,
                                    glyphScale = 0.52f,
                                    tone = LiquidBadgeTone.Neutral,
                                    shape = LiquidBadgeShape.Squircle,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.proxy_empty_tips),
                                    color = colors.textSecondary,
                                    fontSize = 14.5.sp,
                                    textAlign = TextAlign.Center,
                                )
                                if (state.excludeNotSelectable) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    LiquidCapsuleButton(
                                        text = stringResource(R.string.proxy_show_all_groups),
                                        emphasized = true,
                                        onClick = { actions.onToggleExcludeNotSelectable(false) },
                                    )
                                } else if (actions.onOpenProfiles != null) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    LiquidCapsuleButton(
                                        text = stringResource(R.string.proxy_go_to_profiles),
                                        emphasized = true,
                                        onClick = actions.onOpenProfiles,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val columnCount = state.proxyLine.coerceIn(1, 3)
                    val listTopPadding = statusBarTop + HeaderToolbarHeight + animatedSearchBarHeight + HeaderExtraTabHeight
                    val listBottomPadding = navBarBottom + if (state.embeddedInMain) {
                        bottomBarClearance
                    } else {
                        88.dp
                    }

                    HorizontalPager(
                        state = pagerState,
                        key = { index -> "${index}_${state.groupNames[index]}" },
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        val page = state.pages.getOrNull(pageIndex)
                        val groupName = state.groupNames.getOrNull(pageIndex).orEmpty()
                        val rawNodes = page?.nodes.orEmpty()
                        val groupTested = page?.tested == true || groupName in state.testedGroups
                        // 仅当当前组已测速或包含有效延迟数据时才隐藏超时节点，防止未测速组被整页清空
                        val canHideTimeouts = state.hideTimeoutNodes &&
                            (groupTested || rawNodes.any { it.hasValidDelay })
                        val trimmedQuery = searchQuery.trim()
                        val filteredNodes = remember(rawNodes, trimmedQuery, canHideTimeouts) {
                            if (trimmedQuery.isEmpty() && !canHideTimeouts) {
                                rawNodes
                            } else {
                                rawNodes.filter { node ->
                                    val passTimeout = !canHideTimeouts || node.hasValidDelay || !node.isTestableLeaf
                                    val passQuery = trimmedQuery.isEmpty() ||
                                        node.title.contains(trimmedQuery, ignoreCase = true) ||
                                        node.name.contains(trimmedQuery, ignoreCase = true) ||
                                        node.subtitle.contains(trimmedQuery, ignoreCase = true)
                                    passTimeout && passQuery
                                }
                            }
                        }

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

                        // 一键定位到当前选中节点
                        LaunchedEffect(locateSelectedToken) {
                            if (locateSelectedToken > 0 && pageIndex == pagerState.currentPage) {
                                val selectedIdx = filteredNodes.indexOfFirst { it.selected }
                                if (selectedIdx >= 0) {
                                    gridState.animateScrollToItem(selectedIdx)
                                } else if (rawNodes.any { it.selected }) {
                                    toastHostState.enqueue(
                                        message = context.getString(R.string.proxy_selected_node_filtered_out),
                                        duration = ToastDuration.Short,
                                    )
                                } else {
                                    toastHostState.enqueue(
                                        message = context.getString(R.string.no_proxy_selected),
                                        duration = ToastDuration.Short,
                                    )
                                }
                            }
                        }

                        if (rawNodes.isNotEmpty() && filteredNodes.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .imePadding()
                                    .padding(
                                        start = safeStart + 24.dp,
                                        end = safeEnd + 24.dp,
                                        top = listTopPadding,
                                        bottom = listBottomPadding,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidGlassCard(
                                    shape = ContinuousRoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 18.dp),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = stringResource(R.string.proxy_filter_empty),
                                            color = colors.textSecondary,
                                            fontSize = 14.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        LiquidCapsuleButton(
                                            text = stringResource(R.string.proxy_clear_filters),
                                            emphasized = true,
                                            onClick = {
                                                searchQuery = ""
                                                if (state.hideTimeoutNodes) {
                                                    actions.onToggleHideTimeoutNodes(false)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        } else {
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
                                modifier = Modifier
                                    .fillMaxSize()
                                    .imePadding(),
                            ) {
                                val pageSelectable = page?.selectable == true
                                items(
                                    items = filteredNodes,
                                    key = { it.stableKey },
                                    contentType = { "proxy_node" },
                                ) { node ->
                                    ProxyNodeCard(
                                        node = node,
                                        proxyLine = columnCount,
                                        selectable = pageSelectable,
                                        groupTested = groupTested,
                                        onClick = {
                                            actions.onSelectNode(pageIndex, node.name)
                                        },
                                        onUnselectableClick = {
                                            toastHostState.enqueue(
                                                message = context.getString(R.string.proxy_group_not_selectable_tip),
                                                duration = ToastDuration.Short,
                                            )
                                        },
                                        onLongClick = {
                                            showNodeDetailDialog(node, groupTested)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Layer 2（屏幕局部 Chrome）：悬浮顶部栏 + 折叠搜索栏 + 液态分段策略组胶囊栏
            val maxScrimAlpha = when {
                glassTier == GlassRenderTier.Off -> if (isNight) 0.72f else 0.68f
                isNight -> 0.46f
                else -> 0.42f
            }
            val headerScrimBase = colors.windowBackground.copy(alpha = maxScrimAlpha * scrolledScrimAlpha)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to headerScrimBase,
                            0.45f to headerScrimBase.copy(alpha = headerScrimBase.alpha * 0.76f),
                            0.78f to headerScrimBase.copy(alpha = headerScrimBase.alpha * 0.32f),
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
                            start = if (state.embeddedInMain) 18.dp else 6.dp,
                            end = 6.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!state.embeddedInMain) {
                        ProxyCircleGlassButton(
                            iconRes = R.drawable.ic_baseline_arrow_back,
                            contentDescription = stringResource(R.string.navigate_up),
                            iconTint = colors.textPrimary,
                            backdrop = chromeBackdrop,
                            palette = chromePalette,
                            spec = headerButtonSpec,
                            onClick = actions.onBackClick,
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    }

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.proxy),
                            color = colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )

                        if (state.isOfflineMode) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clashLiquidGlass(
                                        shape = OfflinePillShape,
                                        backdrop = chromeBackdrop,
                                        palette = chromePalette,
                                        spec = offlinePillSpec,
                                    )
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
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
                    }

                    if (hasGroups) {
                        ProxyVectorCircleGlassButton(
                            icon = if (effectiveSearchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(
                                if (effectiveSearchExpanded) R.string.close else R.string.search
                            ),
                            iconTint = if (effectiveSearchExpanded || searchQuery.isNotBlank()) {
                                if (isNight) colors.onPrimaryContainer else colors.primary
                            } else {
                                colors.textPrimary
                            },
                            backdrop = chromeBackdrop,
                            palette = chromePalette,
                            spec = headerButtonSpec,
                            onClick = {
                                if (searchExpanded) {
                                    searchExpanded = false
                                    searchQuery = ""
                                } else {
                                    searchExpanded = true
                                }
                            },
                        )

                        ProxyVectorCircleGlassButton(
                            icon = Icons.Rounded.MyLocation,
                            contentDescription = stringResource(R.string.proxy_locate_selected),
                            iconTint = colors.textPrimary,
                            backdrop = chromeBackdrop,
                            palette = chromePalette,
                            spec = headerButtonSpec,
                            onClick = { locateSelectedToken++ },
                        )

                        val flashTint = if (isNight) colors.textPrimary else colors.primary
                        ProxyUrlTestCircleButton(
                            testing = currentPageUrlTesting,
                            tint = flashTint,
                            backdrop = chromeBackdrop,
                            palette = chromePalette,
                            spec = headerButtonSpec,
                            onClick = { actions.onUrlTest(currentPageIndex) },
                        )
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

                // 可折叠节点搜索栏（展开后自动聚焦，支持搜索节点名/协议类型并一键清空）
                AnimatedVisibility(
                    visible = effectiveSearchExpanded,
                    enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                ) {
                    ProxyCollapsibleSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        backdrop = chromeBackdrop,
                        palette = chromePalette,
                        spec = searchBarSpec,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
                    )
                }

                if (hasGroups) {
                    LiquidGlassGroupTabBar(
                        titles = state.groupNames,
                        pagerState = pagerState,
                        backdrop = chromeBackdrop,
                        onTabReselected = { localScrollToTopToken++ },
                        groupSummaries = groupSummaries,
                        modifier = Modifier.padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 2.dp,
                            bottom = 8.dp,
                        ),
                    )
                }
            }

            // 独立 ProxyActivity 入口右下角快捷测速液态玻璃悬浮圆钮（嵌入主壳时由顶栏按钮承接，避免遮挡悬浮底栏）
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
                    ProxyFloatingUrlTestGlassButton(
                        backdrop = chromeBackdrop,
                        palette = chromePalette,
                        onClick = { actions.onUrlTest(currentPageIndex) },
                    )
                }
            }

            // 右上角液态玻璃悬浮菜单（经由 Layer 3 LocalLiquidModalHostState 展示，压在主壳底栏之上并实时折射整页与策略组胶囊栏）
            ProxyMenuOverlay(
                expanded = menuExpanded,
                excludeNotSelectable = state.excludeNotSelectable,
                hideTimeoutNodes = state.hideTimeoutNodes,
                overrideMode = state.overrideMode,
                proxyLine = state.proxyLine,
                proxySort = state.proxySort,
                onDismiss = { menuExpanded = false },
                onToggleExcludeNotSelectable = actions.onToggleExcludeNotSelectable,
                onToggleHideTimeoutNodes = actions.onToggleHideTimeoutNodes,
                onSelectOverrideMode = actions.onSelectOverrideMode,
                onSelectProxyLine = actions.onSelectProxyLine,
                onSelectProxySort = actions.onSelectProxySort,
            )
        }
    }
}

@Composable
private fun ProxyCollapsibleSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: com.github.kr328.clash.design.compose.glass.LiquidGlassSpec,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Row(
        modifier = modifier
            .height(44.dp)
            .clashLiquidGlass(
                shape = ContinuousCapsuleShape,
                backdrop = backdrop,
                palette = palette,
                spec = spec,
            )
            .clip(ContinuousCapsuleShape)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.proxy_search_nodes_hint),
                    color = colors.textSecondary.copy(alpha = 0.72f),
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                ),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        onQueryChange("")
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 独立 ProxyActivity 模式右下角 56dp 圆形液态玻璃测速悬浮按钮：
 * 使用 [LiquidGlassSpecs.FloatingButton] 实时折射底层节点网格与壁纸，带弹性按压微缩与 TV D-Pad 焦点可达。
 */
@Composable
private fun ProxyFloatingUrlTestGlassButton(
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "proxy_floating_url_test_scale",
    )
    val iconTint = if (isNight) colors.textPrimary else colors.primary

    Box(
        modifier = Modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clashLiquidGlass(
                shape = CircleShape,
                backdrop = backdrop,
                palette = palette,
                spec = LiquidGlassSpecs.FloatingButton,
            )
            .clip(CircleShape)
            .then(
                if (focused) {
                    Modifier.border(
                        width = 2.dp,
                        color = colors.primary.copy(alpha = 0.78f),
                        shape = CircleShape,
                    )
                } else {
                    Modifier
                }
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_baseline_flash_on),
            contentDescription = stringResource(R.string.delay_test),
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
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
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "proxy_circle_btn_scale",
    )

    // 外层 48dp 最小触控热区，内层维持 36dp 视觉圆球并补齐 D-Pad 焦点环
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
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
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 2.dp,
                            color = colors.primary.copy(alpha = 0.80f),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    }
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
}

@Composable
private fun ProxyVectorCircleGlassButton(
    icon: ImageVector,
    contentDescription: String,
    iconTint: Color,
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: com.github.kr328.clash.design.compose.glass.LiquidGlassSpec,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "proxy_vector_circle_btn_scale",
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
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
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 2.dp,
                            color = colors.primary.copy(alpha = 0.80f),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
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
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "proxy_url_test_btn_scale",
    )

    // 测速进行中保持可点击，再次点击立即取消当前测速任务，并补齐 48dp 热区与 D-Pad 焦点环
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                enabled = true,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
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
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 2.dp,
                            color = colors.primary.copy(alpha = 0.80f),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    }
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
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = tint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.proxy_cancel_delay_test),
                            tint = tint,
                            modifier = Modifier.size(11.dp),
                        )
                    }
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
}
