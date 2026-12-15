package com.github.kr328.clash.design.compose.screen.logs

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewHeadline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassPillBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.glass.ContinuousCapsuleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.util.format
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

private val LogcatMaxContentWidth = 840.dp
private val FilterBarHeight = 46.dp

private val FilterableLogLevels = listOf(
    LogMessage.Level.Debug to R.string.debug,
    LogMessage.Level.Info to R.string.info,
    LogMessage.Level.Warning to R.string.warning,
    LogMessage.Level.Error to R.string.error,
)

/**
 * 附带单调递增稳定键的日志条目（供 `LazyColumn` 零抖动复用与滑动锚定）。
 */
@Immutable
data class LogcatEntry(
    val sequenceId: Long,
    val message: LogMessage,
)

/**
 * 可复用的 Compose “Logcat” 实时捕捉 / 历史日志查看页入口：
 * - 支持顶栏实时关键字搜索、日志级别胶囊多选过滤（Debug / Info / Warning / Error）、紧凑/舒适密度切换；
 * - [streaming] 为 `true` 时提供暂停/继续实时流、停止录制以及滑离顶部后悬浮“回到最新”胶囊；
 * - [streaming] 为 `false` 时提供删除与导出历史日志入口；
 * - 任意条目支持长按复制并触发触感反馈，移除无实际动作的轻点假高亮。
 */
@Composable
fun LogcatScreen(
    streaming: Boolean,
    entries: List<LogcatEntry>,
    streamUpdateToken: Int,
    onBackClick: () -> Unit,
    onCloseClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onExportClick: () -> Unit,
    onCopyMessage: (LogMessage) -> Unit,
    modifier: Modifier = Modifier,
    totalEntryCount: Int = entries.size,
    isPaused: Boolean = false,
    searchQuery: String = "",
    selectedLevels: Set<LogMessage.Level> = emptySet(),
    onTogglePause: (() -> Unit)? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
    onToggleLevelFilter: ((LogMessage.Level) -> Unit)? = null,
    onClearFilters: (() -> Unit)? = null,
) {
    val colors = ClashLiquidTheme.colors
    val coroutineScope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current

    // 根部仅读取系统栏与挖孔区域（排除 ime），避免搜索键盘弹出动画逐帧触发整页重组
    val rootSafeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val safePadding = rootSafeInsets.asPaddingValues()

    val startPadding = safePadding.calculateStartPadding(layoutDirection) + 14.dp
    val endPadding = safePadding.calculateEndPadding(layoutDirection) + 14.dp
    val topBarBottom = safePadding.calculateTopPadding() + 74.dp
    val listTopPadding = topBarBottom + FilterBarHeight + 10.dp
    val bottomPadding = safePadding.calculateBottomPadding() + 28.dp

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var compactMode by rememberSaveable { mutableStateOf(false) }

    // 兼容未接入 ViewModel 过滤回调的预览或旧调用方：未传回调时自动回落至本地过滤状态
    var localSearchQuery by rememberSaveable { mutableStateOf("") }
    var localSelectedLevels by remember { mutableStateOf<Set<LogMessage.Level>>(emptySet()) }

    val effectiveQuery = if (onSearchQueryChange != null) searchQuery else localSearchQuery
    val effectiveLevels = if (onToggleLevelFilter != null) selectedLevels else localSelectedLevels

    val displayEntries = remember(
        entries,
        effectiveQuery,
        effectiveLevels,
        onSearchQueryChange,
        onToggleLevelFilter,
    ) {
        if (onSearchQueryChange != null && onToggleLevelFilter != null) {
            entries
        } else {
            val trimmed = effectiveQuery.trim()
            if (trimmed.isEmpty() && effectiveLevels.isEmpty()) {
                entries
            } else {
                entries.filter { entry ->
                    val levelOk = effectiveLevels.isEmpty() || entry.message.level in effectiveLevels
                    val queryOk = trimmed.isEmpty() ||
                        entry.message.message.contains(trimmed, ignoreCase = true) ||
                        entry.message.level.name.contains(trimmed, ignoreCase = true)
                    levelOk && queryOk
                }
            }
        }
    }

    val hasActiveFilters = effectiveQuery.isNotBlank() || effectiveLevels.isNotEmpty()
    val updateQuery: (String) -> Unit = { query ->
        if (onSearchQueryChange != null) {
            onSearchQueryChange(query)
        } else {
            localSearchQuery = query
        }
    }
    val toggleLevel: (LogMessage.Level) -> Unit = { level ->
        if (onToggleLevelFilter != null) {
            onToggleLevelFilter(level)
        } else {
            localSelectedLevels = if (level in localSelectedLevels) {
                localSelectedLevels - level
            } else {
                localSelectedLevels + level
            }
        }
    }
    val clearAllFilters: () -> Unit = {
        if (onClearFilters != null) {
            onClearFilters()
        } else {
            localSearchQuery = ""
            localSelectedLevels = emptySet()
        }
    }

    BackHandler(enabled = searchActive) {
        searchActive = false
        updateQuery("")
    }

    val listState = rememberLazyListState()
    var autoScrollPinned by remember(streaming) { mutableStateOf(streaming) }
    var isProgrammaticSnap by remember { mutableStateOf(false) }

    val showBackToLatest by remember(streaming) {
        derivedStateOf {
            streaming &&
                listState.layoutInfo.totalItemsCount > 1 &&
                listState.firstVisibleItemIndex > 1
        }
    }

    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    // 跟踪用户是否停留在列表顶部（索引 0 且偏移 0）：
    // 用户下滑查阅历史日志时自动暂停贴顶跟随，滚回顶部后自动恢复实时跟随。
    LaunchedEffect(listState, streaming) {
        if (!streaming) return@LaunchedEffect
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }.collect { (scrolling, firstIndex, firstOffset) ->
            if (!isProgrammaticSnap) {
                if (scrolling) {
                    autoScrollPinned = firstIndex == 0 && firstOffset == 0
                } else if (firstIndex == 0 && firstOffset == 0) {
                    autoScrollPinned = true
                }
            }
        }
    }

    LaunchedEffect(streamUpdateToken) {
        if (streaming && !isPaused && streamUpdateToken > 0 && displayEntries.isNotEmpty() && autoScrollPinned) {
            isProgrammaticSnap = true
            try {
                listState.scrollToItem(0)
            } finally {
                isProgrammaticSnap = false
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .then(
                    if (localScrollBackdrop != null) {
                        Modifier.layerBackdrop(localScrollBackdrop)
                    } else {
                        Modifier
                    }
                ),
            contentPadding = PaddingValues(
                start = startPadding,
                end = endPadding,
                top = listTopPadding,
                bottom = if (showBackToLatest) bottomPadding + 56.dp else bottomPadding,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 4.dp else 8.dp),
        ) {
            if (displayEntries.isEmpty()) {
                item(key = "logcat_empty") {
                    val isFilteredEmpty = hasActiveFilters && totalEntryCount > 0
                    LiquidGlassCard(
                        shape = ContinuousRoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 22.dp),
                        modifier = Modifier
                            .widthIn(max = LogcatMaxContentWidth)
                            .fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(
                                    when {
                                        isFilteredEmpty -> R.string.logcat_empty_filtered
                                        streaming -> R.string.logcat_empty_streaming
                                        else -> R.string.logcat_empty_file
                                    }
                                ),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            )
                            if (isFilteredEmpty) {
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidCapsuleButton(
                                    text = stringResource(R.string.logcat_clear_filters),
                                    onClick = clearAllFilters,
                                    emphasized = false,
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    items = displayEntries,
                    key = { it.sequenceId },
                ) { entry ->
                    LogcatMessageCard(
                        entry = entry,
                        compactMode = compactMode,
                        onCopyMessage = onCopyMessage,
                        modifier = Modifier
                            .widthIn(max = LogcatMaxContentWidth)
                            .fillMaxWidth(),
                    )
                }
            }
        }

        // 顶部悬浮控制区：液态顶栏（常规/搜索态）+ 常驻日志级别过滤与密度切换条
        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(rootSafeInsets.only(WindowInsetsSides.Horizontal)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (searchActive) {
                    LogcatSearchTopBar(
                        query = effectiveQuery,
                        onQueryChange = updateQuery,
                        onCloseClick = {
                            searchActive = false
                            updateQuery("")
                        },
                        backdrop = topBarBackdrop,
                    )
                } else {
                    val subtitleRes = when {
                        streaming && isPaused -> R.string.logcat_paused_subtitle
                        streaming -> R.string.logcat_streaming_subtitle
                        else -> R.string.logcat_viewer_subtitle
                    }
                    LiquidTopBar(
                        title = stringResource(R.string.logcat),
                        subtitle = stringResource(subtitleRes),
                        onBackClick = onBackClick,
                        actions = {
                            LiquidIconButton(
                                icon = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search),
                                onClick = { searchActive = true },
                                size = 40.dp,
                                useGlassBackground = false,
                            )
                            if (streaming) {
                                if (onTogglePause != null) {
                                    LiquidIconButton(
                                        icon = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = stringResource(
                                            if (isPaused) R.string.logcat_resume else R.string.logcat_pause
                                        ),
                                        onClick = onTogglePause,
                                        size = 40.dp,
                                        useGlassBackground = false,
                                    )
                                }
                                LiquidIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_baseline_stop),
                                    contentDescription = stringResource(R.string.close),
                                    onClick = onCloseClick,
                                    size = 40.dp,
                                    useGlassBackground = false,
                                )
                            } else {
                                LiquidIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_baseline_delete),
                                    contentDescription = stringResource(R.string.delete),
                                    onClick = onDeleteClick,
                                    size = 40.dp,
                                    useGlassBackground = false,
                                )
                                LiquidIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_baseline_publish),
                                    contentDescription = stringResource(R.string.export),
                                    onClick = onExportClick,
                                    size = 40.dp,
                                    useGlassBackground = false,
                                )
                            }
                        },
                        backdrop = topBarBackdrop,
                    )
                }

                LogcatFilterToolbar(
                    selectedLevels = effectiveLevels,
                    compactMode = compactMode,
                    hasActiveFilters = hasActiveFilters,
                    onToggleLevel = toggleLevel,
                    onToggleCompactMode = { compactMode = !compactMode },
                    onClearFilters = clearAllFilters,
                    modifier = Modifier
                        .widthIn(max = LogcatMaxContentWidth + 28.dp)
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }
        }

        // 实时捕捉模式下用户滑离顶部后展示悬浮“回到最新”胶囊
        AnimatedVisibility(
            visible = showBackToLatest,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 18.dp),
        ) {
            CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
                LiquidGlassCard(
                    shape = ContinuousCapsuleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    onClick = {
                        coroutineScope.launch {
                            isProgrammaticSnap = true
                            try {
                                listState.animateScrollToItem(0)
                                autoScrollPinned = true
                            } finally {
                                isProgrammaticSnap = false
                            }
                        }
                    },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.logcat_back_to_latest),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogcatSearchTopBar(
    query: String,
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
                        text = stringResource(R.string.logcat_search_hint),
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

@Composable
private fun LogcatFilterToolbar(
    selectedLevels: Set<LogMessage.Level>,
    compactMode: Boolean,
    hasActiveFilters: Boolean,
    onToggleLevel: (LogMessage.Level) -> Unit,
    onToggleCompactMode: () -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .horizontalScroll(scrollState)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterableLogLevels.forEach { (level, labelRes) ->
            LogcatLevelFilterChip(
                level = level,
                labelRes = labelRes,
                selected = level in selectedLevels,
                onToggle = { onToggleLevel(level) },
            )
        }

        LogcatDensityChip(
            compactMode = compactMode,
            onToggle = onToggleCompactMode,
        )

        if (hasActiveFilters) {
            LogcatClearFilterChip(onClick = onClearFilters)
        }
    }
}

@Composable
private fun LogcatLevelFilterChip(
    level: LogMessage.Level,
    @StringRes labelRes: Int,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val levelColor = resolveLogLevelColor(level)
    val interactionSource = remember { MutableInteractionSource() }

    val backgroundColor = when {
        selected -> levelColor.copy(alpha = if (isNight) 0.28f else 0.18f)
        isGlassOff -> colors.surface
        isNight -> Color(0xFF151922).copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val borderColor = when {
        selected -> levelColor.copy(alpha = if (isNight) 0.75f else 0.65f)
        isGlassOff -> colors.cardBorder
        isNight -> Color.White.copy(alpha = 0.14f)
        else -> Color(0xFF0F172A).copy(alpha = 0.10f)
    }
    val textColor = if (selected) levelColor else colors.textSecondary

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(ContinuousCapsuleShape)
            .background(backgroundColor)
            .border(width = 1.dp, color = borderColor, shape = ContinuousCapsuleShape)
            .focusable(interactionSource = interactionSource)
            .toggleable(
                value = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(ContinuousCapsuleShape)
                .background(levelColor.copy(alpha = if (selected) 1f else 0.65f)),
        )
        Text(
            text = stringResource(labelRes),
            color = textColor,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun LogcatDensityChip(
    compactMode: Boolean,
    onToggle: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val interactionSource = remember { MutableInteractionSource() }

    val backgroundColor = when {
        compactMode -> colors.primary.copy(alpha = if (isNight) 0.22f else 0.14f)
        isGlassOff -> colors.surface
        isNight -> Color(0xFF151922).copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val borderColor = when {
        compactMode -> colors.primary.copy(alpha = if (isNight) 0.62f else 0.50f)
        isGlassOff -> colors.cardBorder
        isNight -> Color.White.copy(alpha = 0.14f)
        else -> Color(0xFF0F172A).copy(alpha = 0.10f)
    }
    val contentColor = if (compactMode) colors.primary else colors.textSecondary

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(ContinuousCapsuleShape)
            .background(backgroundColor)
            .border(width = 1.dp, color = borderColor, shape = ContinuousCapsuleShape)
            .focusable(interactionSource = interactionSource)
            .toggleable(
                value = compactMode,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = { onToggle() },
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = if (compactMode) Icons.Rounded.ViewHeadline else Icons.Rounded.ViewAgenda,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = stringResource(
                if (compactMode) R.string.logcat_density_compact else R.string.logcat_density_comfortable
            ),
            color = contentColor,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = if (compactMode) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun LogcatClearFilterChip(
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(ContinuousCapsuleShape)
            .background(colors.error.copy(alpha = if (isNight) 0.20f else 0.12f))
            .border(
                width = 1.dp,
                color = colors.error.copy(alpha = if (isNight) 0.55f else 0.40f),
                shape = ContinuousCapsuleShape,
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = null,
            tint = colors.error,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(R.string.logcat_clear_filters),
            color = colors.error,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun LogcatMessageCard(
    entry: LogcatEntry,
    compactMode: Boolean,
    onCopyMessage: (LogMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = ClashLiquidTheme.colors
    val cardShape = ContinuousRoundedCornerShape(if (compactMode) 12.dp else 16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val levelColor = resolveLogLevelColor(entry.message.level)
    val formattedTime = remember(entry.sequenceId, entry.message.time) {
        entry.message.time.format(context, includeDate = false, includeTime = true)
    }

    // 移除无实际操作的轻点按压高亮，仅在长按复制时提供明确触感反馈
    LightweightGlassCard(
        shape = cardShape,
        contentPadding = PaddingValues(0.dp),
        onClick = null,
        modifier = modifier,
    ) {
        val cardModifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .focusable(interactionSource = interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onLongClickLabel = stringResource(R.string.age_key_copy),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCopyMessage(entry.message)
                },
                onClick = {},
            )

        if (compactMode) {
            val shortLevelTag = remember(entry.message.level) {
                entry.message.level.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            }
            val compactTime = remember(formattedTime) {
                formattedTime.substringBefore('.')
            }
            Row(
                modifier = cardModifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .clip(ContinuousRoundedCornerShape(5.dp))
                        .background(levelColor.copy(alpha = 0.16f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = shortLevelTag,
                        color = levelColor,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = compactTime,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = entry.message.message,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 15.5.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Column(
                modifier = cardModifier.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiquidGlassPillBadge(
                        text = entry.message.level.name,
                        tintColor = levelColor,
                        contentColor = levelColor,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = formattedTime,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = entry.message.message,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
            }
        }
    }
}

@Composable
private fun resolveLogLevelColor(level: LogMessage.Level): Color {
    val colors = ClashLiquidTheme.colors
    return when (level) {
        LogMessage.Level.Debug -> colors.textSecondary
        LogMessage.Level.Info -> colors.primary
        LogMessage.Level.Warning -> colors.delayMedium
        LogMessage.Level.Error -> colors.error
        LogMessage.Level.Silent,
        LogMessage.Level.Unknown -> colors.textSecondary
    }
}
