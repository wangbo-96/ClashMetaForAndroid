package com.github.kr328.clash.design.compose.screen.logs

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.LogFile
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.toBytesString
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val LogsMaxContentWidth = 680.dp

/**
 * 可复用的 Compose “日志” 主列表页入口（供 [com.github.kr328.clash.design.LogsDesign]
 * 与 Phase 6 `NavHost` 直接调用）：
 * - 顶部悬浮液态栏提供清空全部历史日志入口（无日志时自动禁用）；
 * - 首卡为完整折射液态玻璃的「启动 Clash 日志捕捉」入口卡；
 * - 下方历史日志列表按时间倒序展示时间与文件大小，采用 [LightweightGlassCard] 与稳定 `fileName` 键保障 120Hz 滚动性能。
 */
@Composable
fun LogsScreen(
    logs: List<LogFile>,
    onBackClick: () -> Unit,
    onStartLogcat: () -> Unit,
    onDeleteAll: () -> Unit,
    onOpenFile: (LogFile) -> Unit,
    modifier: Modifier = Modifier,
    fileSizes: Map<String, Long> = emptyMap(),
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()

    val startPadding = safePadding.calculateStartPadding(layoutDirection) + 16.dp
    val endPadding = safePadding.calculateEndPadding(layoutDirection) + 16.dp
    val topPadding = safePadding.calculateTopPadding() + 82.dp
    val bottomPadding = safePadding.calculateBottomPadding() + 28.dp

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
            item(key = "start_logcat") {
                LiquidGlassCard(
                    shape = ContinuousRoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onClick = onStartLogcat,
                    modifier = Modifier
                        .widthIn(max = LogsMaxContentWidth)
                        .fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiquidIconBadge(
                            painter = painterResource(R.drawable.ic_baseline_adb),
                            size = 40.dp,
                            glyphScale = 0.56f,
                            tone = LiquidBadgeTone.Primary,
                            shape = LiquidBadgeShape.Squircle,
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.clash_logcat),
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.tap_to_start),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            item(key = "history_header") {
                Text(
                    text = stringResource(R.string.history),
                    color = colors.primary,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                    ),
                    modifier = Modifier
                        .widthIn(max = LogsMaxContentWidth)
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 8.dp, bottom = 2.dp),
                )
            }

            if (logs.isEmpty()) {
                item(key = "logs_empty") {
                    // 空历史占位卡全屏仅一张，使用完整折射液态玻璃卡保持视觉质感
                    LiquidGlassCard(
                        shape = ContinuousRoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 22.dp),
                        modifier = Modifier
                            .widthIn(max = LogsMaxContentWidth)
                            .fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.logs_history_empty),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            )
                        }
                    }
                }
            } else {
                items(
                    items = logs,
                    key = { it.fileName },
                ) { file ->
                    val sizeBytes = fileSizes[file.fileName]
                    val subtitleText = remember(file.fileName, file.date, sizeBytes) {
                        val dateText = file.date.format(context)
                        if (sizeBytes != null && sizeBytes >= 0L) {
                            "$dateText · ${sizeBytes.toBytesString()}"
                        } else {
                            dateText
                        }
                    }
                    LightweightGlassCard(
                        shape = ContinuousRoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        onClick = { onOpenFile(file) },
                        modifier = Modifier
                            .widthIn(max = LogsMaxContentWidth)
                            .fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiquidIconBadge(
                                painter = painterResource(R.drawable.ic_outline_article),
                                size = 36.dp,
                                glyphScale = 0.56f,
                                tone = LiquidBadgeTone.Neutral,
                                shape = LiquidBadgeShape.Squircle,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.fileName,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subtitleText,
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.textSecondary.copy(alpha = 0.55f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = stringResource(R.string.logs),
                onBackClick = onBackClick,
                actions = {
                    LiquidIconButton(
                        icon = ImageVector.vectorResource(R.drawable.ic_baseline_clear_all),
                        contentDescription = stringResource(R.string.delete_all_logs),
                        onClick = onDeleteAll,
                        enabled = logs.isNotEmpty(),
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
