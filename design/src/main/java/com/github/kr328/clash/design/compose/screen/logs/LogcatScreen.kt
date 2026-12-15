package com.github.kr328.clash.design.compose.screen.logs

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.util.format

/**
 * 附带单调递增稳定键的日志条目（供 `LazyColumn` 零抖动复用与滑动锚定）。
 */
@Immutable
data class LogcatEntry(
    val sequenceId: Long,
    val message: LogMessage,
)

/**
 * 可复用的 Compose “Logcat” 实时捕捉 / 历史日志查看页入口（供 [com.github.kr328.clash.design.LogcatDesign]
 * 与 Phase 6 `NavHost` 直接调用）：
 * - [streaming] 为 `true` 时：顶部展示停止录制按钮，列表倒序将最新日志置顶，并在用户贴顶时自动跟随最新日志；
 * - [streaming] 为 `false` 时：顶部展示删除与导出按钮，按时间顺序浏览历史日志；
 * - 任意条目支持长按复制到剪贴板，列表卡片统一使用 [LightweightGlassCard] 严守 120Hz 红线。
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
) {
    val colors = ClashLiquidTheme.colors
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()

    val startPadding = safePadding.calculateStartPadding(layoutDirection) + 14.dp
    val endPadding = safePadding.calculateEndPadding(layoutDirection) + 14.dp
    val topPadding = safePadding.calculateTopPadding() + 82.dp
    val bottomPadding = safePadding.calculateBottomPadding() + 24.dp

    val listState = rememberLazyListState()
    var autoScrollPinned by remember(streaming) { mutableStateOf(streaming) }
    var isProgrammaticSnap by remember { mutableStateOf(false) }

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
        if (streaming && streamUpdateToken > 0 && entries.isNotEmpty() && autoScrollPinned) {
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
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = startPadding,
                end = endPadding,
                top = topPadding,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (entries.isEmpty()) {
                item(key = "logcat_empty") {
                    LightweightGlassCard(
                        shape = ContinuousRoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    if (streaming) R.string.logcat_empty_streaming else R.string.logcat_empty_file
                                ),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            )
                        }
                    }
                }
            } else {
                items(
                    items = entries,
                    key = { it.sequenceId },
                ) { entry ->
                    LogcatMessageCard(
                        entry = entry,
                        onCopyMessage = onCopyMessage,
                    )
                }
            }
        }

        LiquidTopBar(
            title = stringResource(R.string.logcat),
            subtitle = stringResource(
                if (streaming) R.string.logcat_streaming_subtitle else R.string.logcat_viewer_subtitle
            ),
            onBackClick = onBackClick,
            actions = {
                if (streaming) {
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
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        )
    }
}

@Composable
private fun LogcatMessageCard(
    entry: LogcatEntry,
    onCopyMessage: (LogMessage) -> Unit,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val cardShape = ContinuousRoundedCornerShape(16.dp)
    val levelColor = resolveLogLevelColor(entry.message.level)
    val formattedTime = remember(entry.sequenceId, entry.message.time) {
        entry.message.time.format(context, includeDate = false, includeTime = true)
    }

    LightweightGlassCard(
        shape = cardShape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        onClick = null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .focusable()
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.age_key_copy),
                onLongClick = { onCopyMessage(entry.message) },
                onClick = {},
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(ContinuousRoundedCornerShape(6.dp))
                        .background(levelColor.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = entry.message.level.name,
                        color = levelColor,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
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
