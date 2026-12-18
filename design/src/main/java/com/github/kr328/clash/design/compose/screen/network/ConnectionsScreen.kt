package com.github.kr328.clash.design.compose.screen.network

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.ConnectionItem
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidAlertResult
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassDivider
import com.github.kr328.clash.design.compose.components.LiquidGlassPillBadge
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.glass.ContinuousCapsuleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.util.toBytesString
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ConnectionsMaxWidth = 760.dp
private val SummaryCardShape = ContinuousRoundedCornerShape(22.dp)
private val ConnectionCardShape = ContinuousRoundedCornerShape(18.dp)
private val DetailFieldCardShape = ContinuousRoundedCornerShape(14.dp)

/**
 * 实时连接筛选条件。
 */
enum class ConnectionFilter {
    All,
    Proxy,
    Direct,
    Tcp,
    Udp,
}

/**
 * 实时连接排序方式。
 */
enum class ConnectionSort {
    Newest,
    TrafficDesc,
}

/**
 * 单条连接列表渲染模型：附带已在后台线程解析并缓存的应用名称，避免组合期间触发 PackageManager IO。
 */
@Immutable
data class ConnectionRowUiModel(
    val item: ConnectionItem,
    val appLabel: String?,
)

/**
 * 实时连接监控页面不可变界面状态。
 */
@Immutable
data class ConnectionsUiState(
    val clashRunning: Boolean = false,
    val isLoading: Boolean = false,
    val isPaused: Boolean = false,
    val activeCount: Int = 0,
    val memoryBytes: Long = 0L,
    val uploadTotalBytes: Long = 0L,
    val downloadTotalBytes: Long = 0L,
    val snapshotTimeMs: Long = 0L,
    val searchQuery: String = "",
    val selectedFilter: ConnectionFilter = ConnectionFilter.All,
    val sortMode: ConnectionSort = ConnectionSort.Newest,
    val items: List<ConnectionRowUiModel> = emptyList(),
    val lastError: String? = null,
)

/**
 * 实时连接监控页面交互回调集合。
 */
@Immutable
data class ConnectionsScreenActions(
    val onBack: () -> Unit,
    val onTogglePause: () -> Unit,
    val onSearchQueryChange: (String) -> Unit,
    val onSelectFilter: (ConnectionFilter) -> Unit,
    val onToggleSort: () -> Unit,
    val onClearFilters: () -> Unit,
    val onCloseConnection: (id: String) -> Unit,
    val onCloseAllConnections: () -> Unit,
    val onCopyText: (text: String) -> Unit,
    val onOpenDnsQuery: (domain: String) -> Unit,
)

/**
 * 实时连接监控页面（iOS 26 Liquid Glass 设计规范）：
 * - 顶栏使用 [LiquidTopBar] 实时折射滚动内容，支持搜索态切换、暂停/继续与一键关闭全部确认；
 * - 顶部摘要卡使用单张 [LiquidGlassCard]；
 * - 所有列表卡片与详情面板内部行严格使用 [LightweightGlassCard] 控制渲染预算，保障 120Hz 滚动流畅。
 */
@Composable
fun ConnectionsScreen(
    state: ConnectionsUiState,
    actions: ConnectionsScreenActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val modalHostState = LocalLiquidModalHostState.current
    val coroutineScope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current

    // 根部排除 IME 防止软键盘动画期间整页频繁重组，由 LazyColumn 独立承担 imePadding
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

    fun confirmCloseAllConnections() {
        val count = state.activeCount
        if (count <= 0) return
        coroutineScope.launch {
            val result = modalHostState.showAlert(
                title = context.getString(R.string.conn_close_all_title),
                message = context.getString(R.string.conn_close_all_message, count),
                confirmLabel = context.getString(R.string.conn_close_all_confirm),
                dismissLabel = context.getString(R.string.cancel),
                cancellable = true,
            )
            if (result == LiquidAlertResult.Confirmed) {
                actions.onCloseAllConnections()
            }
        }
    }

    fun openConnectionDetailSheet(row: ConnectionRowUiModel) {
        val primaryTarget = resolvePrimaryTarget(row.item)
        modalHostState.showBottomSheet(
            title = context.getString(R.string.conn_detail_title),
            subtitle = primaryTarget,
            cancellable = true,
        ) { dismiss ->
            ConnectionDetailSheetContent(
                row = row,
                nowMs = state.snapshotTimeMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                onCopyDomain = { domain ->
                    actions.onCopyText(domain)
                },
                onOpenDnsQuery = { domain ->
                    dismiss()
                    actions.onOpenDnsQuery(domain)
                },
                onCloseConnection = { id ->
                    dismiss()
                    actions.onCloseConnection(id)
                },
            )
        }
    }

    val hasActiveFilters = state.searchQuery.isNotBlank() || state.selectedFilter != ConnectionFilter.All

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
                ConnectionsOfflineView(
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
                        key = "connections_summary_card",
                        contentType = "summary_card",
                    ) {
                        ConnectionsSummaryCard(
                            state = state,
                            modifier = Modifier
                                .widthIn(max = ConnectionsMaxWidth)
                                .fillMaxWidth(),
                        )
                    }

                    item(
                        key = "connections_filter_toolbar",
                        contentType = "filter_toolbar",
                    ) {
                        ConnectionsFilterAndSortBar(
                            selectedFilter = state.selectedFilter,
                            sortMode = state.sortMode,
                            onSelectFilter = actions.onSelectFilter,
                            onToggleSort = actions.onToggleSort,
                            modifier = Modifier
                                .widthIn(max = ConnectionsMaxWidth)
                                .fillMaxWidth(),
                        )
                    }

                    if (state.isLoading && state.activeCount == 0 && state.items.isEmpty()) {
                        item(
                            key = "connections_loading",
                            contentType = "loading",
                        ) {
                            LightweightGlassCard(
                                shape = ConnectionCardShape,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                                modifier = Modifier
                                    .widthIn(max = ConnectionsMaxWidth)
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
                    } else if (state.items.isEmpty()) {
                        item(
                            key = "connections_empty",
                            contentType = "empty",
                        ) {
                            ConnectionsEmptyCard(
                                isFilteredEmpty = hasActiveFilters && state.activeCount > 0,
                                onClearFilters = actions.onClearFilters,
                                modifier = Modifier
                                    .widthIn(max = ConnectionsMaxWidth)
                                    .fillMaxWidth(),
                            )
                        }
                    } else {
                        items(
                            items = state.items,
                            key = { it.item.id },
                            contentType = { "connection_item" },
                        ) { row ->
                            ConnectionItemCard(
                                row = row,
                                snapshotTimeMs = state.snapshotTimeMs,
                                onClick = { openConnectionDetailSheet(row) },
                                onCloseClick = { actions.onCloseConnection(row.item.id) },
                                modifier = Modifier
                                    .widthIn(max = ConnectionsMaxWidth)
                                    .fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            if (searchActive) {
                NetworkSearchTopBar(
                    query = state.searchQuery,
                    placeholder = stringResource(R.string.conn_search_hint),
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
                    stringResource(R.string.conn_title_with_count, state.activeCount)
                } else {
                    stringResource(R.string.conn_title)
                }
                val subtitleText = if (state.clashRunning) {
                    stringResource(
                        if (state.isPaused) R.string.conn_subtitle_paused else R.string.conn_subtitle_polling
                    )
                } else {
                    null
                }
                LiquidTopBar(
                    title = titleText,
                    subtitle = subtitleText,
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
                            LiquidIconButton(
                                icon = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = stringResource(
                                    if (state.isPaused) R.string.conn_action_resume else R.string.conn_action_pause
                                ),
                                onClick = actions.onTogglePause,
                                size = 40.dp,
                                iconSize = 20.dp,
                                tint = if (state.isPaused) colors.delayMedium else colors.textPrimary,
                                useGlassBackground = false,
                            )
                            LiquidIconButton(
                                icon = Icons.Rounded.DeleteSweep,
                                contentDescription = stringResource(R.string.conn_action_close_all),
                                onClick = ::confirmCloseAllConnections,
                                enabled = state.activeCount > 0,
                                size = 40.dp,
                                iconSize = 20.dp,
                                tint = colors.error,
                                useGlassBackground = false,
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
 * 顶部连接摘要大卡（整页唯一的 [LiquidGlassCard]）：
 * 展示活跃连接数、内核内存占用以及累计上下行流量，全部数值启用等宽数字 `tnum` 避免轮询跳动。
 */
@Composable
private fun ConnectionsSummaryCard(
    state: ConnectionsUiState,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current

    val memoryText = remember(state.memoryBytes) {
        state.memoryBytes.coerceAtLeast(0L).toBytesString()
    }
    val uploadText = remember(state.uploadTotalBytes) {
        "↑ ${state.uploadTotalBytes.coerceAtLeast(0L).toBytesString()}"
    }
    val downloadText = remember(state.downloadTotalBytes) {
        "↓ ${state.downloadTotalBytes.coerceAtLeast(0L).toBytesString()}"
    }

    LiquidGlassCard(
        modifier = modifier,
        shape = SummaryCardShape,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummaryMetricCell(
                    label = stringResource(R.string.conn_summary_active),
                    value = state.activeCount.toString(),
                    valueColor = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetricCell(
                    label = stringResource(R.string.conn_summary_memory),
                    value = memoryText,
                    valueColor = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            LiquidGlassDivider(horizontalPadding = 0.dp)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummaryMetricCell(
                    label = stringResource(R.string.conn_summary_upload),
                    value = uploadText,
                    valueColor = resolveNetworkSemanticForeground(colors.delayMedium, isNight),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetricCell(
                    label = stringResource(R.string.conn_summary_download),
                    value = downloadText,
                    valueColor = resolveNetworkSemanticForeground(colors.delayFast, isNight),
                    modifier = Modifier.weight(1f),
                )
            }

            if (!state.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                NetworkNoticeBanner(
                    text = state.lastError,
                    accentColor = colors.error,
                )
            }
        }
    }
}

@Composable
private fun SummaryMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    Column(modifier = modifier) {
        Text(
            text = label,
            color = colors.textSecondary,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = valueColor,
            style = TextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 筛选胶囊栏（全部 / 代理 / 直连 / TCP / UDP）与排序切换胶囊（最新 / 流量大优先）。
 */
@Composable
private fun ConnectionsFilterAndSortBar(
    selectedFilter: ConnectionFilter,
    sortMode: ConnectionSort,
    onSelectFilter: (ConnectionFilter) -> Unit,
    onToggleSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier.horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ConnectionFilterChip(
            labelRes = R.string.conn_filter_all,
            selected = selectedFilter == ConnectionFilter.All,
            onClick = { onSelectFilter(ConnectionFilter.All) },
        )
        ConnectionFilterChip(
            labelRes = R.string.conn_filter_proxy,
            selected = selectedFilter == ConnectionFilter.Proxy,
            onClick = { onSelectFilter(ConnectionFilter.Proxy) },
        )
        ConnectionFilterChip(
            labelRes = R.string.conn_filter_direct,
            selected = selectedFilter == ConnectionFilter.Direct,
            onClick = { onSelectFilter(ConnectionFilter.Direct) },
        )
        ConnectionFilterChip(
            labelRes = R.string.conn_filter_tcp,
            selected = selectedFilter == ConnectionFilter.Tcp,
            onClick = { onSelectFilter(ConnectionFilter.Tcp) },
        )
        ConnectionFilterChip(
            labelRes = R.string.conn_filter_udp,
            selected = selectedFilter == ConnectionFilter.Udp,
            onClick = { onSelectFilter(ConnectionFilter.Udp) },
        )

        ConnectionSortToggleChip(
            sortMode = sortMode,
            onClick = onToggleSort,
        )
    }
}

@Composable
private fun ConnectionFilterChip(
    @StringRes labelRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NetworkSelectableCapsuleChip(
        text = stringResource(labelRes),
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun ConnectionSortToggleChip(
    sortMode: ConnectionSort,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val interactionSource = remember { MutableInteractionSource() }
    val isTrafficSort = sortMode == ConnectionSort.TrafficDesc

    val bgColor = when {
        isTrafficSort -> colors.primary.copy(alpha = if (isNight) 0.22f else 0.14f)
        isGlassOff -> colors.surface
        isNight -> Color(0xFF151922).copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val borderColor = when {
        isTrafficSort -> colors.primary.copy(alpha = if (isNight) 0.60f else 0.48f)
        isGlassOff -> colors.cardBorder
        isNight -> Color.White.copy(alpha = 0.14f)
        else -> Color(0xFF0F172A).copy(alpha = 0.10f)
    }
    val contentColor = if (isTrafficSort) colors.textPrimary else colors.textSecondary

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 34.dp)
                .clip(ContinuousCapsuleShape)
                .background(bgColor)
                .border(width = 1.dp, color = borderColor, shape = ContinuousCapsuleShape)
                .liquidPressHighlight(interactionSource, ContinuousCapsuleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapVert,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = stringResource(
                    if (isTrafficSort) R.string.conn_sort_traffic else R.string.conn_sort_newest
                ),
                color = contentColor,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.5.sp,
                    fontWeight = if (isTrafficSort) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * 单条活跃连接卡片（严格使用 [LightweightGlassCard]，列表高频轮询与 120Hz 滚动零掉帧）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionItemCard(
    row: ConnectionRowUiModel,
    snapshotTimeMs: Long,
    onClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val item = row.item

    val primaryTarget = remember(item.host, item.sniffHost, item.destinationIP, item.destinationPort) {
        resolvePrimaryTarget(item)
    }
    val protocolLabel = remember(item.network) {
        item.network.ifBlank { "-" }.uppercase(Locale.US)
    }
    val appDisplayName = remember(row.appLabel, item.process, item.uid) {
        when {
            !row.appLabel.isNullOrBlank() -> row.appLabel
            item.process.isNotBlank() -> item.process
            item.uid > 0 -> "UID ${item.uid}"
            else -> ""
        }
    }
    val ruleDisplay = remember(item.rule, item.rulePayload) {
        formatRuleDisplay(item.rule, item.rulePayload)
    }
    val chainDisplay = remember(item.chains) {
        formatReversedChains(item.chains)
    }
    val trafficAndDuration = remember(item.upload, item.download, item.start, snapshotTimeMs, context) {
        val up = item.upload.coerceAtLeast(0L).toBytesString()
        val down = item.download.coerceAtLeast(0L).toBytesString()
        val duration = formatElapsedDuration(item.start, snapshotTimeMs, context)
        if (duration.isNotEmpty()) {
            "↑ $up  ↓ $down · $duration"
        } else {
            "↑ $up  ↓ $down"
        }
    }

    val isUdp = item.network.equals("udp", ignoreCase = true)
    val protocolTint = if (isUdp) colors.delayMedium else colors.primary
    val protocolTextColor = if (isUdp) {
        resolveNetworkSemanticForeground(colors.delayMedium, isNight)
    } else {
        colors.textPrimary
    }

    val leafAdapter = item.chains.firstOrNull()?.trim().orEmpty()
    val chainColor = when {
        leafAdapter.equals("REJECT", ignoreCase = true) ||
            leafAdapter.equals("REJECT-DROP", ignoreCase = true) ->
            resolveNetworkSemanticForeground(colors.error, isNight)
        leafAdapter.equals("DIRECT", ignoreCase = true) ->
            colors.textSecondary
        else ->
            resolveNetworkSemanticForeground(colors.delayFast, isNight)
    }

    LightweightGlassCard(
        shape = ConnectionCardShape,
        contentPadding = PaddingValues(0.dp),
        onClick = onClick,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 12.dp),
        ) {
            // 第一行：目标主机 + 单条断开按钮（48dp 最小触控热区）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = primaryTarget,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 20.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (appDisplayName.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = appDisplayName,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                LightweightCircleIconAction(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.conn_action_close_single),
                    tint = colors.error,
                    onClick = onCloseClick,
                )
            }

            // 第二行：协议徽章、入站类型与命中规则
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LiquidGlassPillBadge(
                    text = protocolLabel,
                    tintColor = if (isUdp) protocolTint else Color.Unspecified,
                    contentColor = protocolTextColor,
                )
                if (item.type.isNotBlank()) {
                    LiquidGlassPillBadge(
                        text = item.type,
                        tintColor = Color.Unspecified,
                        contentColor = colors.textSecondary,
                    )
                }
                if (ruleDisplay.isNotEmpty()) {
                    LiquidGlassPillBadge(
                        text = ruleDisplay,
                        tintColor = Color.Unspecified,
                        contentColor = colors.textPrimary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 第三行：反转代理链（策略组 -> 节点）+ 流量与持续时长
            if (chainDisplay.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Route,
                        contentDescription = null,
                        tint = chainColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = chainDisplay,
                        color = chainColor,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Text(
                text = trafficAndDuration,
                color = colors.textSecondary,
                style = TextStyle(
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}

/**
 * 连接详情底部弹窗内容：完整展示所有字段并提供“复制域名”、“查此域名 DNS”和“断开此连接”。
 */
@Composable
private fun ConnectionDetailSheetContent(
    row: ConnectionRowUiModel,
    nowMs: Long,
    onCopyDomain: (String) -> Unit,
    onOpenDnsQuery: (String) -> Unit,
    onCloseConnection: (String) -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val glassTier = LocalGlassRenderTier.current
    val innerButtonTier = if (glassTier == GlassRenderTier.Off) {
        GlassRenderTier.Off
    } else {
        GlassRenderTier.Lightweight
    }

    val item = row.item
    val maxScrollHeight = (configuration.screenHeightDp * 0.50f).dp.coerceIn(220.dp, 420.dp)
    val copyTarget = remember(item.host, item.sniffHost, item.destinationIP) {
        item.host.ifBlank { item.sniffHost }.ifBlank { item.destinationIP }.trim()
    }
    val dnsQueryTarget = remember(item.host, item.sniffHost, item.destinationIP) {
        item.host.ifBlank { item.sniffHost }.ifBlank { item.destinationIP }.trim()
    }
    val destinationAddr = remember(item.destinationIP, item.destinationPort) {
        formatIpPort(item.destinationIP, item.destinationPort)
    }
    val sourceAddr = remember(item.sourceIP, item.sourcePort) {
        formatIpPort(item.sourceIP, item.sourcePort)
    }
    val appSummary = remember(row.appLabel, item.process) {
        when {
            !row.appLabel.isNullOrBlank() && item.process.isNotBlank() && row.appLabel != item.process ->
                "${row.appLabel} (${item.process})"
            !row.appLabel.isNullOrBlank() -> row.appLabel
            item.process.isNotBlank() -> item.process
            else -> ""
        }
    }
    val ruleSummary = remember(item.rule, item.rulePayload) {
        formatRuleDisplay(item.rule, item.rulePayload)
    }
    val chainSummary = remember(item.chains) {
        formatReversedChains(item.chains)
    }
    val trafficSummary = remember(item.upload, item.download) {
        "↑ ${item.upload.coerceAtLeast(0L).toBytesString()}  /  ↓ ${item.download.coerceAtLeast(0L).toBytesString()}"
    }
    val startTimeText = remember(item.start) {
        formatTimestamp(item.start)
    }
    val durationText = remember(item.start, nowMs, context) {
        formatElapsedDuration(item.start, nowMs, context)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxScrollHeight)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (item.host.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_host),
                    value = item.host,
                    monospace = true,
                )
            }
            if (item.sniffHost.isNotBlank() && item.sniffHost != item.host) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_sniff_host),
                    value = item.sniffHost,
                    monospace = true,
                )
            }
            if (destinationAddr.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_destination),
                    value = destinationAddr,
                    monospace = true,
                )
            }
            if (sourceAddr.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_source),
                    value = sourceAddr,
                    monospace = true,
                )
            }
            DetailKeyValueRow(
                label = stringResource(R.string.conn_detail_network),
                value = item.network.ifBlank { "-" }.uppercase(Locale.US),
            )
            if (item.type.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_inbound_type),
                    value = item.type,
                )
            }
            if (appSummary.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_app),
                    value = appSummary,
                )
            }
            if (item.uid > 0) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_uid),
                    value = item.uid.toString(),
                    monospace = true,
                )
            }
            if (ruleSummary.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_rule),
                    value = ruleSummary,
                )
            }
            if (chainSummary.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_chains),
                    value = chainSummary,
                )
            }
            DetailKeyValueRow(
                label = stringResource(R.string.conn_detail_traffic),
                value = trafficSummary,
                tabularNumbers = true,
            )
            if (startTimeText.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_start_time),
                    value = startTimeText,
                    tabularNumbers = true,
                )
            }
            if (durationText.isNotBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.conn_detail_duration),
                    value = durationText,
                    tabularNumbers = true,
                )
            }
            DetailKeyValueRow(
                label = stringResource(R.string.conn_detail_id),
                value = item.id,
                monospace = true,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.conn_action_copy_domain),
                icon = Icons.Rounded.ContentCopy,
                emphasized = false,
                enabled = copyTarget.isNotEmpty(),
                tier = innerButtonTier,
                onClick = { onCopyDomain(copyTarget) },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            )
            LiquidCapsuleButton(
                text = stringResource(R.string.conn_action_query_dns),
                icon = Icons.Rounded.Dns,
                emphasized = true,
                enabled = dnsQueryTarget.isNotEmpty(),
                tier = innerButtonTier,
                onClick = { onOpenDnsQuery(dnsQueryTarget) },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        LiquidCapsuleButton(
            text = stringResource(R.string.conn_action_disconnect),
            icon = Icons.Rounded.Close,
            emphasized = false,
            tier = innerButtonTier,
            onClick = { onCloseConnection(item.id) },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
        )
    }
}

@Composable
private fun ConnectionsOfflineView(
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
            shape = SummaryCardShape,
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
                    text = stringResource(R.string.conn_offline_title),
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    ),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.conn_offline_desc),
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
private fun ConnectionsEmptyCard(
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
        shape = ConnectionCardShape,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 26.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(
                    if (isFilteredEmpty) R.string.conn_empty_filtered else R.string.conn_empty_active
                ),
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                textAlign = TextAlign.Center,
            )
            if (isFilteredEmpty) {
                Spacer(modifier = Modifier.height(12.dp))
                LiquidCapsuleButton(
                    text = stringResource(R.string.conn_clear_filters),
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
 * 同包共用的轻量化搜索顶栏（实时连接与分流规则复用，保持一致的搜索交互体验）。
 */
@Composable
internal fun NetworkSearchTopBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onCloseClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LiquidTopBar(
        titleContent = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { focusManager.clearFocus() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
        },
        navigationIcon = {
            LiquidIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.close),
                onClick = onCloseClick,
                size = 40.dp,
                useGlassBackground = false,
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                LiquidIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    onClick = { onQueryChange("") },
                    size = 38.dp,
                    iconSize = 19.dp,
                    useGlassBackground = false,
                )
            }
        },
        wrapTitleInCapsule = true,
        backdrop = backdrop,
        modifier = modifier,
    )
}

/**
 * 同包共用的轻量化可选筛选胶囊（外层强制 48dp 最小触控热区，内层保持精致胶囊比例）。
 */
@Composable
internal fun NetworkSelectableCapsuleChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Color.Unspecified,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedAccent = if (accentColor != Color.Unspecified) accentColor else colors.primary

    val bgColor = when {
        selected -> resolvedAccent.copy(alpha = if (isNight) 0.24f else 0.14f)
        isGlassOff -> colors.surface
        isNight -> Color(0xFF151922).copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val borderColor = when {
        selected -> resolvedAccent.copy(alpha = if (isNight) 0.68f else 0.56f)
        isGlassOff -> colors.cardBorder
        isNight -> Color.White.copy(alpha = 0.14f)
        else -> Color(0xFF0F172A).copy(alpha = 0.10f)
    }
    val textColor = when {
        selected && accentColor != Color.Unspecified ->
            resolveNetworkSemanticForeground(accentColor, isNight)
        selected -> colors.textPrimary
        else -> colors.textSecondary
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 34.dp)
                .clip(ContinuousCapsuleShape)
                .background(bgColor)
                .border(width = 1.dp, color = borderColor, shape = ContinuousCapsuleShape)
                .liquidPressHighlight(interactionSource, ContinuousCapsuleShape)
                .padding(horizontal = 13.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = textColor,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * 同包共用的轻量化紧凑提示条（离线或异常原因展示）。
 */
@Composable
internal fun NetworkNoticeBanner(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val foreground = resolveNetworkSemanticForeground(accentColor, isNight)
    val bgColor = accentColor.copy(alpha = if (isGlassOff) 0.14f else if (isNight) 0.16f else 0.10f)
    val borderColor = accentColor.copy(alpha = if (isNight) 0.36f else 0.28f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DetailFieldCardShape)
            .background(bgColor)
            .border(width = 0.75.dp, color = borderColor, shape = DetailFieldCardShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 同包共用的详情键值行卡片（严格使用 [LightweightGlassCard]，避免弹窗内嵌套实时折射）。
 */
@Composable
internal fun DetailKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    tabularNumbers: Boolean = false,
) {
    val colors = ClashLiquidTheme.colors
    LightweightGlassCard(
        shape = DetailFieldCardShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label,
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = colors.textPrimary,
                style = TextStyle(
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
                    fontFeatureSettings = if (tabularNumbers) "tnum" else null,
                ),
            )
        }
    }
}

/**
 * 列表行内轻量圆形图标按钮：外层保证 48dp 最小触控热区，内层呈现 34dp 轻量圆形底衬。
 */
@Composable
private fun LightweightCircleIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val interactionSource = remember { MutableInteractionSource() }

    val circleBg = when {
        isGlassOff -> colors.surfaceVariant
        isNight -> Color.White.copy(alpha = 0.08f)
        else -> Color(0xFF0F172A).copy(alpha = 0.05f)
    }

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .focusable(interactionSource = interactionSource)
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
                .size(34.dp)
                .clip(CircleShape)
                .background(circleBg)
                .liquidPressHighlight(interactionSource, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 依据日夜模式微调语义色前景对比度，确保绿/琥珀/红文案在半透明玻璃底上清晰易读。
 */
internal fun resolveNetworkSemanticForeground(accentColor: Color, isNight: Boolean): Color {
    return if (isNight) {
        lerp(accentColor, Color.White, 0.24f)
    } else {
        lerp(accentColor, Color.Black, 0.10f)
    }
}

internal fun resolvePrimaryTarget(item: ConnectionItem): String {
    if (item.host.isNotBlank()) {
        return item.host
    }
    if (item.sniffHost.isNotBlank()) {
        return item.sniffHost
    }
    return formatIpPort(item.destinationIP, item.destinationPort)
}

internal fun formatIpPort(ip: String, port: String): String {
    val cleanIp = ip.trim()
    val cleanPort = port.trim()
    if (cleanIp.isEmpty()) return cleanPort
    if (cleanPort.isEmpty()) return cleanIp
    return if (cleanIp.contains(':')) {
        "[$cleanIp]:$cleanPort"
    } else {
        "$cleanIp:$cleanPort"
    }
}

internal fun formatRuleDisplay(rule: String, rulePayload: String): String {
    val cleanRule = rule.trim()
    val cleanPayload = rulePayload.trim()
    return when {
        cleanRule.isEmpty() -> cleanPayload
        cleanPayload.isEmpty() -> cleanRule
        else -> "$cleanRule · $cleanPayload"
    }
}

internal fun formatReversedChains(chains: List<String>): String {
    if (chains.isEmpty()) return ""
    return chains.asReversed()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" → ")
}

private fun formatElapsedDuration(
    startMillis: Long,
    nowMillis: Long,
    context: android.content.Context,
): String {
    if (startMillis <= 0L) return ""
    val effectiveNow = if (nowMillis > 0L) nowMillis else System.currentTimeMillis()
    val totalSeconds = ((effectiveNow - startMillis) / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> context.getString(R.string.conn_duration_hours, hours, minutes)
        minutes > 0L -> context.getString(R.string.conn_duration_minutes, minutes, seconds)
        else -> context.getString(R.string.conn_duration_seconds, seconds)
    }
}

private fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return ""
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(millis))
    }.getOrDefault("")
}
