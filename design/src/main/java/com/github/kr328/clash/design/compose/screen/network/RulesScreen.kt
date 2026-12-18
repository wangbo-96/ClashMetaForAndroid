package com.github.kr328.clash.design.compose.screen.network

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.RuleItem
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassPillBadge
import com.github.kr328.clash.design.compose.components.LiquidGlassSwitch
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RulesMaxWidth = 760.dp
private val RuleCardShape = ContinuousRoundedCornerShape(18.dp)
private val RulesOfflineCardShape = ContinuousRoundedCornerShape(22.dp)

/**
 * 分流规则列表筛选条件。
 */
enum class RuleFilter {
    All,
    Hit,
    Disabled,
}

/**
 * 分流规则页面不可变界面状态。
 */
@Immutable
data class RulesUiState(
    val clashRunning: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val totalCount: Int = 0,
    val hitRuleCount: Int = 0,
    val disabledRuleCount: Int = 0,
    val searchQuery: String = "",
    val selectedFilter: RuleFilter = RuleFilter.All,
    val rules: List<RuleItem> = emptyList(),
    val togglingIndices: Set<Int> = emptySet(),
    val lastError: String? = null,
)

/**
 * 分流规则页面交互回调集合。
 */
@Immutable
data class RulesScreenActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onSearchQueryChange: (String) -> Unit,
    val onSelectFilter: (RuleFilter) -> Unit,
    val onClearFilters: () -> Unit,
    val onToggleRuleDisabled: (index: Int, disabled: Boolean) -> Unit,
    val onCopyRule: (RuleItem) -> Unit,
)

/**
 * 分流规则查看与单条启停页面（iOS 26 Liquid Glass 设计规范）：
 * - 顶栏支持总数显示、按类型/内容/目标策略搜索与手动刷新；
 * - 列表支持下拉刷新与 `LightweightGlassCard` 120Hz 高性能复用，每条规则均带 [LiquidGlassSwitch] 实时开关。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(
    state: RulesUiState,
    actions: RulesScreenActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val modalHostState = LocalLiquidModalHostState.current
    val layoutDirection = LocalLayoutDirection.current

    val rootSafeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val safePadding = rootSafeInsets.asPaddingValues()
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp

    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    var searchActive by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.clashRunning) {
        if (!state.clashRunning && searchActive) {
            searchActive = false
            actions.onSearchQueryChange("")
        }
    }

    BackHandler(enabled = searchActive) {
        searchActive = false
        actions.onSearchQueryChange("")
    }

    fun openRuleDetailSheet(rule: RuleItem) {
        val subtitle = buildString {
            append("#")
            append(rule.index + 1)
            append(" · ")
            append(rule.type)
        }
        modalHostState.showBottomSheet(
            title = context.getString(R.string.rules_detail_title),
            subtitle = subtitle,
            cancellable = true,
        ) { dismiss ->
            RuleDetailSheetContent(
                rule = rule,
                onCopyRule = {
                    actions.onCopyRule(rule)
                },
                onToggleDisabled = { nextDisabled ->
                    dismiss()
                    actions.onToggleRuleDisabled(rule.index, nextDisabled)
                },
            )
        }
    }

    val hasActiveFilters = state.searchQuery.isNotBlank() || state.selectedFilter != RuleFilter.All
    val pullRefreshState = rememberPullToRefreshState()

    Box(modifier = modifier.fillMaxSize()) {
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
            if (!state.clashRunning) {
                RulesOfflineView(
                    onBack = actions.onBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = startInset + 20.dp,
                            end = endInset + 20.dp,
                            top = topBarClearance,
                            bottom = bottomClearance,
                        ),
                )
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = actions.onRefresh,
                    state = pullRefreshState,
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullRefreshState,
                            isRefreshing = state.isRefreshing,
                            containerColor = colors.surface,
                            color = colors.primary,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = topBarClearance),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding(),
                        contentPadding = PaddingValues(
                            start = startInset + 16.dp,
                            end = endInset + 16.dp,
                            top = topBarClearance + 8.dp,
                            bottom = bottomClearance,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        item(
                            key = "rules_filter_bar",
                            contentType = "filter_bar",
                        ) {
                            RulesFilterSection(
                                selectedFilter = state.selectedFilter,
                                totalCount = state.totalCount,
                                hitRuleCount = state.hitRuleCount,
                                disabledRuleCount = state.disabledRuleCount,
                                filteredCount = state.rules.size,
                                showFilteredSummary = hasActiveFilters || state.totalCount > 0,
                                lastError = state.lastError,
                                onSelectFilter = actions.onSelectFilter,
                                modifier = Modifier
                                    .widthIn(max = RulesMaxWidth)
                                    .fillMaxWidth(),
                            )
                        }

                        if (state.isLoading && state.totalCount == 0 && state.rules.isEmpty()) {
                            item(
                                key = "rules_loading",
                                contentType = "loading",
                            ) {
                                LightweightGlassCard(
                                    shape = RuleCardShape,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                                    modifier = Modifier
                                        .widthIn(max = RulesMaxWidth)
                                        .fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CircularProgressIndicator(
                                            color = colors.primary,
                                            strokeWidth = 2.2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = stringResource(R.string.loading),
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                        } else if (state.rules.isEmpty()) {
                            item(
                                key = "rules_empty",
                                contentType = "empty",
                            ) {
                                RulesEmptyCard(
                                    isFilteredEmpty = hasActiveFilters && state.totalCount > 0,
                                    onClearFilters = actions.onClearFilters,
                                    modifier = Modifier
                                        .widthIn(max = RulesMaxWidth)
                                        .fillMaxWidth(),
                                )
                            }
                        } else {
                            items(
                                items = state.rules,
                                key = { it.index },
                                contentType = { "rule_item" },
                            ) { rule ->
                                RuleItemCard(
                                    rule = rule,
                                    isToggling = rule.index in state.togglingIndices,
                                    onToggleDisabled = { disabled ->
                                        actions.onToggleRuleDisabled(rule.index, disabled)
                                    },
                                    onClick = { openRuleDetailSheet(rule) },
                                    onLongClick = { actions.onCopyRule(rule) },
                                    modifier = Modifier
                                        .widthIn(max = RulesMaxWidth)
                                        .fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            if (searchActive) {
                NetworkSearchTopBar(
                    query = state.searchQuery,
                    placeholder = stringResource(R.string.rules_search_hint),
                    onQueryChange = actions.onSearchQueryChange,
                    onCloseClick = {
                        searchActive = false
                        actions.onSearchQueryChange("")
                    },
                    backdrop = topBarBackdrop,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(rootSafeInsets.only(WindowInsetsSides.Horizontal)),
                )
            } else {
                val titleText = if (state.clashRunning) {
                    stringResource(R.string.rules_title_with_count, state.totalCount)
                } else {
                    stringResource(R.string.rules_title)
                }
                LiquidTopBar(
                    title = titleText,
                    onBackClick = actions.onBack,
                    actions = {
                        if (state.clashRunning) {
                            LiquidIconButton(
                                icon = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search),
                                onClick = { searchActive = true },
                                size = 40.dp,
                                iconSize = 20.dp,
                                useGlassBackground = false,
                            )
                            RulesRefreshTopBarButton(
                                isRefreshing = state.isLoading || state.isRefreshing,
                                onClick = actions.onRefresh,
                            )
                        }
                    },
                    backdrop = topBarBackdrop,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(rootSafeInsets.only(WindowInsetsSides.Horizontal)),
                )
            }
        }
    }
}

/**
 * 顶栏同步旋转刷新按钮（48dp 最小触控热区，刷新期持续顺时针旋转）。
 */
@Composable
private fun RulesRefreshTopBarButton(
    isRefreshing: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }

    val rotation = if (isRefreshing) {
        val transition = rememberInfiniteTransition(label = "rules_refresh_spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "rules_refresh_angle",
        )
        angle
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .focusable(enabled = !isRefreshing, interactionSource = interactionSource)
            .clickable(
                enabled = !isRefreshing,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_baseline_sync),
            contentDescription = stringResource(R.string.rules_action_refresh),
            tint = colors.textPrimary,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    rotationZ = rotation
                    alpha = if (isRefreshing) 0.65f else 1f
                },
        )
    }
}

/**
 * 顶部筛选胶囊区（全部 / 已命中 / 已禁用）及筛选结果计数与错误提示条。
 */
@Composable
private fun RulesFilterSection(
    selectedFilter: RuleFilter,
    totalCount: Int,
    hitRuleCount: Int,
    disabledRuleCount: Int,
    filteredCount: Int,
    showFilteredSummary: Boolean,
    lastError: String?,
    onSelectFilter: (RuleFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val scrollState = rememberScrollState()

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NetworkSelectableCapsuleChip(
                text = "${stringResource(R.string.rules_filter_all)} $totalCount",
                selected = selectedFilter == RuleFilter.All,
                onClick = { onSelectFilter(RuleFilter.All) },
            )
            NetworkSelectableCapsuleChip(
                text = "${stringResource(R.string.rules_filter_hit)} $hitRuleCount",
                selected = selectedFilter == RuleFilter.Hit,
                accentColor = colors.delayFast,
                onClick = { onSelectFilter(RuleFilter.Hit) },
            )
            NetworkSelectableCapsuleChip(
                text = "${stringResource(R.string.rules_filter_disabled)} $disabledRuleCount",
                selected = selectedFilter == RuleFilter.Disabled,
                accentColor = colors.delayMedium,
                onClick = { onSelectFilter(RuleFilter.Disabled) },
            )
        }

        if (showFilteredSummary) {
            Text(
                text = stringResource(R.string.rules_filtered_summary, filteredCount, totalCount),
                color = colors.textSecondary,
                style = TextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )
        }

        if (!lastError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            NetworkNoticeBanner(
                text = lastError,
                accentColor = colors.error,
            )
        }
    }
}

/**
 * 单条分流规则卡片（严格使用 [LightweightGlassCard]，禁用态自动降透明并展示徽章标示）：
 * - 左侧主区域支持单击弹出完整规则详情、长按触发震动反馈并一键复制；
 * - 右侧 [LiquidGlassSwitch] 独占 48dp+ 触控热区，支持运行时热切换 `setRuleDisabled`。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun RuleItemCard(
    rule: RuleItem,
    isToggling: Boolean,
    onToggleDisabled: (disabled: Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val haptics = LocalHapticFeedback.current
    val rowInteractionSource = remember { MutableInteractionSource() }
    val switchInteractionSource = remember { MutableInteractionSource() }

    val isEnabled = !rule.disabled
    val contentAlpha = if (rule.disabled) 0.52f else 1f
    val payloadDisplay = rule.payload.ifBlank { stringResource(R.string.rules_payload_any) }

    val typeAccent = resolveRuleTypeAccent(rule.type, colors)
    val proxyColor = resolveProxyTargetColor(rule.proxy, colors, isNight)

    LightweightGlassCard(
        shape = RuleCardShape,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧规则主体：支持点击看详情 + 长按直接复制，与右侧开关热区完全分离
            Column(
                modifier = Modifier
                    .weight(1f)
                    .liquidPressHighlight(rowInteractionSource, RuleCardShape)
                    .focusable(interactionSource = rowInteractionSource)
                    .combinedClickable(
                        interactionSource = rowInteractionSource,
                        indication = null,
                        onClick = onClick,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                    )
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)
                    .graphicsLayer { alpha = contentAlpha },
            ) {
                // 顶行：序号 + 规则类型标签 + 禁用徽章
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "#${rule.index + 1}",
                        color = colors.textSecondary,
                        style = TextStyle(
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    LiquidGlassPillBadge(
                        text = rule.type.ifBlank { "-" },
                        tintColor = typeAccent,
                        contentColor = if (typeAccent != Color.Unspecified) {
                            resolveNetworkSemanticForeground(typeAccent, isNight)
                        } else {
                            colors.textPrimary
                        },
                    )
                    if (rule.disabled) {
                        LiquidGlassPillBadge(
                            text = stringResource(R.string.rules_disabled_badge),
                            tintColor = colors.error,
                            contentColor = resolveNetworkSemanticForeground(colors.error, isNight),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 规则匹配内容（payload）
                Text(
                    text = payloadDisplay,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(6.dp))

                // 底行：目标策略组 + 规则集条目数（size > 0）+ 命中次数
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = proxyColor,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = rule.proxy.ifBlank { "-" },
                            color = proxyColor,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (rule.size > 0) {
                        Text(
                            text = stringResource(R.string.rules_size_entries, rule.size),
                            color = colors.textSecondary,
                            style = TextStyle(
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                    }

                    Text(
                        text = stringResource(R.string.rules_hit_count, rule.hitCount),
                        color = if (rule.hitCount > 0L) {
                            resolveNetworkSemanticForeground(colors.delayFast, isNight)
                        } else {
                            colors.textSecondary
                        },
                        style = TextStyle(
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (rule.hitCount > 0L) FontWeight.SemiBold else FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                }
            }

            // 右侧独立开关触控区（最小 54x48dp，防止误触卡片本体）
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 58.dp, minHeight = 48.dp)
                    .padding(end = 10.dp)
                    .focusable(enabled = !isToggling, interactionSource = switchInteractionSource)
                    .toggleable(
                        value = isEnabled,
                        enabled = !isToggling,
                        role = Role.Switch,
                        interactionSource = switchInteractionSource,
                        indication = null,
                        onValueChange = { nextEnabled ->
                            onToggleDisabled(!nextEnabled)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassSwitch(
                    checked = isEnabled,
                    onCheckedChange = null,
                    enabled = !isToggling,
                )
            }
        }
    }
}

/**
 * 分流规则详情底部弹窗：展示序号、类型、内容、策略、规则集大小、命中/未命中统计及一键复制与启停按钮。
 */
@Composable
private fun RuleDetailSheetContent(
    rule: RuleItem,
    onCopyRule: () -> Unit,
    onToggleDisabled: (nextDisabled: Boolean) -> Unit,
) {
    val configuration = LocalConfiguration.current
    val glassTier = LocalGlassRenderTier.current
    val innerButtonTier = if (glassTier == GlassRenderTier.Off) {
        GlassRenderTier.Off
    } else {
        GlassRenderTier.Lightweight
    }

    val maxScrollHeight = (configuration.screenHeightDp * 0.48f).dp.coerceIn(220.dp, 400.dp)
    val payloadText = rule.payload.ifBlank { stringResource(R.string.rules_payload_any) }
    val lastHitText = remember(rule.hitAt) {
        if (rule.hitAt > 0L) {
            runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(rule.hitAt))
            }.getOrDefault("")
        } else {
            ""
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxScrollHeight)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_index),
                value = "#${rule.index + 1}",
                monospace = true,
                tabularNumbers = true,
            )
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_type),
                value = rule.type.ifBlank { "-" },
            )
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_payload),
                value = payloadText,
                monospace = rule.payload.isNotBlank(),
            )
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_proxy),
                value = rule.proxy.ifBlank { "-" },
            )
            if (rule.size > 0) {
                DetailKeyValueRow(
                    label = stringResource(R.string.rules_detail_size),
                    value = rule.size.toString(),
                    tabularNumbers = true,
                )
            }
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_hit_count),
                value = rule.hitCount.toString(),
                tabularNumbers = true,
            )
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_miss_count),
                value = rule.missCount.toString(),
                tabularNumbers = true,
            )
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_hit_at),
                value = lastHitText.ifBlank { stringResource(R.string.rules_detail_never_hit) },
                tabularNumbers = lastHitText.isNotBlank(),
            )
            DetailKeyValueRow(
                label = stringResource(R.string.rules_detail_status),
                value = stringResource(
                    if (rule.disabled) R.string.rules_disabled_badge else R.string.rules_enabled_badge
                ),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.rules_action_copy),
                icon = Icons.Rounded.ContentCopy,
                emphasized = false,
                tier = innerButtonTier,
                onClick = onCopyRule,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            )
            LiquidCapsuleButton(
                text = stringResource(
                    if (rule.disabled) R.string.rules_action_enable else R.string.rules_action_disable
                ),
                icon = if (rule.disabled) Icons.Rounded.CheckCircleOutline else Icons.Rounded.Block,
                emphasized = true,
                tier = innerButtonTier,
                onClick = { onToggleDisabled(!rule.disabled) },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            )
        }
    }
}

@Composable
private fun RulesOfflineView(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val glassTier = LocalGlassRenderTier.current
    val innerButtonTier = if (glassTier == GlassRenderTier.Off) {
        GlassRenderTier.Off
    } else {
        GlassRenderTier.Lightweight
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassCard(
            shape = RulesOfflineCardShape,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 26.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LiquidIconBadge(
                    icon = Icons.Rounded.WifiOff,
                    size = 48.dp,
                    glyphScale = 0.52f,
                    tone = LiquidBadgeTone.Neutral,
                    shape = LiquidBadgeShape.Circle,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.rules_offline_title),
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    ),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.rules_offline_desc),
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    ),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(18.dp))
                LiquidCapsuleButton(
                    text = stringResource(R.string.conn_offline_back),
                    emphasized = true,
                    tier = innerButtonTier,
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = 140.dp, minHeight = 48.dp),
                )
            }
        }
    }
}

@Composable
private fun RulesEmptyCard(
    isFilteredEmpty: Boolean,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val glassTier = LocalGlassRenderTier.current
    val innerButtonTier = if (glassTier == GlassRenderTier.Off) {
        GlassRenderTier.Off
    } else {
        GlassRenderTier.Lightweight
    }

    LightweightGlassCard(
        shape = RuleCardShape,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 26.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Rule,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (isFilteredEmpty) R.string.rules_empty_filtered else R.string.rules_empty
                ),
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                textAlign = TextAlign.Center,
            )
            if (isFilteredEmpty) {
                Spacer(modifier = Modifier.height(12.dp))
                LiquidCapsuleButton(
                    text = stringResource(R.string.rules_clear_filters),
                    emphasized = false,
                    tier = innerButtonTier,
                    onClick = onClearFilters,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
            }
        }
    }
}

/**
 * 为常见规则类型赋予克制的语义色标识，提升扫描辨识度。
 */
private fun resolveRuleTypeAccent(
    type: String,
    colors: com.github.kr328.clash.design.compose.theme.ClashExtendedColors,
): Color {
    val upper = type.uppercase(Locale.US)
    return when {
        upper == "MATCH" -> colors.delayMedium
        upper.startsWith("GEO") || upper.startsWith("RULE-SET") -> colors.delayFast
        upper.startsWith("PROCESS") || upper.startsWith("UID") -> colors.delayMedium
        else -> Color.Unspecified
    }
}

private fun resolveProxyTargetColor(
    proxy: String,
    colors: com.github.kr328.clash.design.compose.theme.ClashExtendedColors,
    isNight: Boolean,
): Color {
    val trimmed = proxy.trim()
    return when {
        trimmed.equals("REJECT", ignoreCase = true) ||
            trimmed.equals("REJECT-DROP", ignoreCase = true) ->
            resolveNetworkSemanticForeground(colors.error, isNight)
        trimmed.equals("DIRECT", ignoreCase = true) ->
            colors.textSecondary
        else ->
            resolveNetworkSemanticForeground(colors.delayFast, isNight)
    }
}
