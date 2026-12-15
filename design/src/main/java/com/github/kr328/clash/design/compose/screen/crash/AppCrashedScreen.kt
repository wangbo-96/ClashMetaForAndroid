package com.github.kr328.clash.design.compose.screen.crash

import android.app.Activity
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val CrashLogMaxContentWidth = 840.dp
private const val CRASH_LINES_PER_CHUNK = 45
private const val MAX_FALLBACK_SHARE_CHARS = 200_000

@Immutable
private data class CrashLogChunk(
    val index: Int,
    val content: String,
)

/**
 * 将长崩溃堆栈按行切块，交给 `LazyColumn` 按需布局与回收，避免单块巨型 `Text` 造成首帧与滚动卡顿。
 */
private fun splitCrashLogIntoChunks(
    logs: String,
    linesPerChunk: Int = CRASH_LINES_PER_CHUNK,
): List<CrashLogChunk> {
    if (logs.isBlank()) return emptyList()
    val lines = logs.lineSequence().toList()
    if (lines.isEmpty()) return emptyList()

    val chunks = ArrayList<CrashLogChunk>((lines.size + linesPerChunk - 1) / linesPerChunk)
    var index = 0
    var start = 0
    while (start < lines.size) {
        val end = (start + linesPerChunk).coerceAtMost(lines.size)
        chunks.add(
            CrashLogChunk(
                index = index,
                content = lines.subList(start, end).joinToString("\n"),
            )
        )
        index += 1
        start = end
    }
    return chunks
}

private fun shareCrashLogsFallback(context: Context, logs: String) {
    if (logs.isBlank()) return
    val payload = if (logs.length > MAX_FALLBACK_SHARE_CHARS) {
        logs.take(MAX_FALLBACK_SHARE_CHARS) + "\n\n... (truncated)"
    } else {
        logs
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.application_crashed))
        putExtra(Intent.EXTRA_TEXT, payload)
    }
    val chooser = Intent.createChooser(sendIntent, context.getString(R.string.crash_share_logs))
    runCatching { context.startActivity(chooser) }
}

private fun restartAppFallback(context: Context) {
    val launchIntent = context.packageManager
        .getLaunchIntentForPackage(context.packageName)
        ?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
    if (launchIntent != null) {
        runCatching { context.startActivity(launchIntent) }
    }
    (context as? Activity)?.finishAffinity()
}

/**
 * 可复用的 Compose “应用崩溃” 诊断日志页入口：
 * - 顶部悬浮液态栏提供一键复制与系统分享入口；
 * - 主体采用 `LazyColumn` 按 45 行分块渲染崩溃日志，每块支持长按划选，顶部提供“分享日志 / 复制日志 / 重启应用”操作卡。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppCrashedScreen(
    logs: String,
    onBackClick: () -> Unit,
    onCopyLogs: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    onShareLogs: (() -> Unit)? = null,
    onRestartApp: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()

    val startPadding = safePadding.calculateStartPadding(layoutDirection) + 16.dp
    val endPadding = safePadding.calculateEndPadding(layoutDirection) + 16.dp
    val topPadding = safePadding.calculateTopPadding() + 82.dp
    val bottomPadding = safePadding.calculateBottomPadding() + 28.dp

    val logChunks = remember(logs) {
        splitCrashLogIntoChunks(logs)
    }

    val handleShare: () -> Unit = {
        if (onShareLogs != null) {
            onShareLogs()
        } else {
            shareCrashLogsFallback(context, logs)
        }
    }
    val handleRestart: () -> Unit = {
        if (onRestartApp != null) {
            onRestartApp()
        } else {
            restartAppFallback(context)
        }
    }

    // 采集可滚动正文层，供悬浮液态顶栏在滚动时实时折射下方卡片与文字
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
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
                top = topPadding,
                bottom = bottomPadding,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 快捷操作卡：支持系统分享、一键复制与重启应用，日志为空或仍在收集时仍可直接重启应用
            item(key = "crash_actions") {
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .widthIn(max = CrashLogMaxContentWidth)
                        .fillMaxWidth(),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiquidCapsuleButton(
                            text = stringResource(R.string.crash_restart_app),
                            icon = Icons.Rounded.Refresh,
                            onClick = handleRestart,
                            emphasized = true,
                        )
                        LiquidCapsuleButton(
                            text = stringResource(R.string.crash_share_logs),
                            icon = Icons.Rounded.Share,
                            onClick = handleShare,
                            enabled = logs.isNotBlank(),
                            emphasized = false,
                        )
                        LiquidCapsuleButton(
                            text = stringResource(R.string.crash_copy_logs),
                            icon = ImageVector.vectorResource(R.drawable.ic_baseline_content_copy),
                            onClick = onCopyLogs,
                            enabled = logs.isNotBlank(),
                            emphasized = false,
                        )
                    }
                }
            }

            when {
                isLoading -> {
                    item(key = "crash_loading") {
                        LightweightGlassCard(
                            shape = ContinuousRoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
                            modifier = Modifier
                                .widthIn(max = CrashLogMaxContentWidth)
                                .fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    color = colors.primary,
                                    strokeWidth = 2.4.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.size(12.dp))
                                Text(
                                    text = stringResource(R.string.crash_loading_logs),
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                )
                            }
                        }
                    }
                }

                logChunks.isEmpty() -> {
                    item(key = "crash_empty") {
                        // 区分“收集中”与“未捕获到日志”，避免日志为空时永久显示“正在收集”
                        LightweightGlassCard(
                            shape = ContinuousRoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
                            modifier = Modifier
                                .widthIn(max = CrashLogMaxContentWidth)
                                .fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.crash_no_logs),
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                )
                            }
                        }
                    }
                }

                else -> {
                    items(
                        items = logChunks,
                        key = { it.index },
                    ) { chunk ->
                        LightweightGlassCard(
                            shape = ContinuousRoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .widthIn(max = CrashLogMaxContentWidth)
                                .fillMaxWidth(),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = chunk.content,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = stringResource(R.string.application_crashed),
                onBackClick = onBackClick,
                actions = {
                    LiquidIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.crash_share_logs),
                        onClick = handleShare,
                        enabled = logs.isNotBlank(),
                        size = 40.dp,
                        useGlassBackground = false,
                    )
                    LiquidIconButton(
                        icon = ImageVector.vectorResource(R.drawable.ic_baseline_content_copy),
                        contentDescription = stringResource(R.string.crash_copy_logs),
                        onClick = onCopyLogs,
                        enabled = logs.isNotBlank(),
                        size = 40.dp,
                        useGlassBackground = false,
                    )
                },
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}
