package com.github.kr328.clash.design.compose.screen.unlock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.UnlockItem
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassCircleActionButton
import com.github.kr328.clash.design.compose.components.LiquidGlassPillBadge
import com.github.kr328.clash.design.compose.components.LiquidGlassProgressBar
import com.github.kr328.clash.design.compose.components.LiquidGlassRadioIndicator
import com.github.kr328.clash.design.compose.components.LiquidGlassTextField
import com.github.kr328.clash.design.compose.components.LiquidGlassVerticalDivider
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

private val UnlockContentMaxWidth = 680.dp
private val ControlCardShape = ContinuousRoundedCornerShape(22.dp)
private val TargetSelectorShape = ContinuousRoundedCornerShape(14.dp)
private val BannerNoticeShape = ContinuousRoundedCornerShape(14.dp)
private val PlatformCardShape = ContinuousRoundedCornerShape(18.dp)
private val TargetOptionCardShape = ContinuousRoundedCornerShape(14.dp)

/**
 * 流媒体与 AI 解锁测试页面（Liquid Glass 视觉与 120Hz 性能规范）：
 * - 顶栏采用 [LiquidTopBar] 实时折射滚动内容；
 * - 顶部控制与统计大卡使用 1 张 [LiquidGlassCard]；
 * - 滚动列表中的所有平台结果卡片与目标选择弹窗条目均严格使用 [LightweightGlassCard]，避免滚动期离屏开销。
 */
@Composable
fun UnlockTestScreen(
    state: UnlockTestUiState,
    actions: UnlockTestScreenActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val modalHostState = LocalLiquidModalHostState.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    // 采集滚动内容层，供上方悬浮液态顶栏实时折射
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    val isTesting = state.isCheckingAll || state.loadingServiceIds.isNotEmpty()

    // 供 BottomSheet 实时读取最新节点列表与回调，防止打开弹窗后刷新节点清单未同步更新
    val latestTargetsState = rememberUpdatedState(state.availableTargets)
    val latestSelectedProxyState = rememberUpdatedState(state.selectedProxyName)
    val latestModeLabelState = rememberUpdatedState(state.tunnelModeLabel)
    val latestCurrentExitNodeState = rememberUpdatedState(state.currentExitNodeName)
    val latestOnSelectTargetState = rememberUpdatedState(actions.onSelectTarget)
    val latestOnRefreshTargetsState = rememberUpdatedState(actions.onRefreshTargets)

    fun openTargetPickerSheet() {
        actions.onRefreshTargets()
        modalHostState.showBottomSheet(
            title = context.getString(R.string.unlock_target_sheet_title),
            subtitle = context.getString(R.string.unlock_target_sheet_subtitle),
            cancellable = true,
        ) { dismiss ->
            UnlockTargetPickerSheetContent(
                targets = latestTargetsState.value,
                selectedProxyName = latestSelectedProxyState.value,
                tunnelModeLabel = latestModeLabelState.value,
                currentExitNodeName = latestCurrentExitNodeState.value,
                onSelectTarget = { proxyName ->
                    latestOnSelectTargetState.value.invoke(proxyName)
                    dismiss()
                },
                onRefreshTargets = {
                    latestOnRefreshTargetsState.value.invoke()
                },
                onClose = dismiss,
            )
        }
    }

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
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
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
                    key = "unlock_control_card",
                    contentType = "control_card",
                ) {
                    UnlockControlOverviewCard(
                        state = state,
                        isTesting = isTesting,
                        onOpenTargetPicker = ::openTargetPickerSheet,
                        onStartCheckAll = actions.onStartCheckAll,
                        onCancelCheck = actions.onCancelCheck,
                        modifier = Modifier
                            .widthIn(max = UnlockContentMaxWidth)
                            .fillMaxWidth(),
                    )
                }

                items(
                    items = state.items,
                    key = { it.id },
                    contentType = { "unlock_item" },
                ) { item ->
                    val isItemLoading = item.id in state.loadingServiceIds
                    UnlockPlatformResultCard(
                        item = item,
                        isLoading = isItemLoading,
                        recheckEnabled = state.clashRunning && !state.isCheckingAll && !isItemLoading,
                        onRecheckClick = { actions.onCheckSingle(item.id) },
                        modifier = Modifier
                            .widthIn(max = UnlockContentMaxWidth)
                            .fillMaxWidth(),
                    )
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = stringResource(R.string.unlock_test),
                onBackClick = actions.onBack,
                actions = {
                    if (isTesting) {
                        LiquidIconButton(
                            icon = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.unlock_stop_test),
                            onClick = actions.onCancelCheck,
                            size = 40.dp,
                            iconSize = 20.dp,
                            tint = colors.error,
                            useGlassBackground = false,
                        )
                    } else {
                        LiquidIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.unlock_start_all),
                            onClick = actions.onStartCheckAll,
                            enabled = state.clashRunning,
                            size = 40.dp,
                            iconSize = 20.dp,
                            tint = colors.textPrimary,
                            useGlassBackground = false,
                        )
                    }
                },
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

/**
 * 顶部概览与控制大卡（整页唯一的 [LiquidGlassCard]）：
 * 包含测试出口选择器、服务离线/错误提示条、统计胶囊、全部测试/停止主按钮及进度条。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlockControlOverviewCard(
    state: UnlockTestUiState,
    isTesting: Boolean,
    onOpenTargetPicker: () -> Unit,
    onStartCheckAll: () -> Unit,
    onCancelCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val glassTier = LocalGlassRenderTier.current
    // 位于 LiquidGlassCard 内部的按钮采用 Lightweight 档位，避免嵌套 AGSL 折射
    val innerButtonTier = if (glassTier == GlassRenderTier.Off) {
        GlassRenderTier.Off
    } else {
        GlassRenderTier.Lightweight
    }

    val targetLabel = stringResource(R.string.unlock_target_label)
    val currentExitLabel = stringResource(R.string.unlock_target_current_exit)
    val currentExitDesc = stringResource(R.string.unlock_target_current_exit_desc)
    val isCurrentExit = state.selectedProxyName == null
    val matchedOption = remember(state.availableTargets, state.selectedProxyName) {
        state.availableTargets.firstOrNull { it.proxyName == state.selectedProxyName }
    }

    val displayTargetLabel = if (isCurrentExit && state.tunnelModeLabel.isNotBlank()) {
        "$targetLabel · ${state.tunnelModeLabel}"
    } else {
        targetLabel
    }

    val matchedLabel = matchedOption?.label?.takeIf { it.isNotBlank() }
    val displayTargetTitle = when {
        state.selectedTargetLabel.isNotBlank() -> state.selectedTargetLabel
        matchedLabel != null -> matchedLabel
        !state.selectedProxyName.isNullOrBlank() -> state.selectedProxyName
        else -> currentExitLabel
    }

    val displayCurrentExitNode = if (isCurrentExit) {
        state.currentExitNodeName.trim()
    } else {
        ""
    }

    val displayTargetSubtitle = if (isCurrentExit) {
        // 已解析到当前落地节点时直接展示节点名称行；直连模式或服务未启动时回落展示模式与分流说明
        if (displayCurrentExitNode.isNotEmpty()) "" else currentExitDesc
    } else {
        val parts = buildList {
            matchedOption?.groupName?.takeIf { it.isNotBlank() }?.let(::add)
            matchedOption?.subtitle?.takeIf { it.isNotBlank() }?.let(::add)
        }
        parts.joinToString(" · ")
    }

    // 按状态统计三类结果数量
    var unlockedCount = 0
    var limitedCount = 0
    var unavailableCount = 0
    for (item in state.items) {
        when (item.status) {
            UnlockItem.Status.Yes -> unlockedCount++
            UnlockItem.Status.OriginalsOnly, UnlockItem.Status.Soon -> limitedCount++
            UnlockItem.Status.No, UnlockItem.Status.Failed -> unavailableCount++
            UnlockItem.Status.Pending -> Unit
        }
    }

    val totalCount = state.items.size
    val completedCount = state.items.count { item ->
        item.status != UnlockItem.Status.Pending && item.id !in state.loadingServiceIds
    }
    val progress: Float? = if (totalCount > 0 && completedCount > 0) {
        (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    LiquidGlassCard(
        modifier = modifier,
        shape = ControlCardShape,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. 测试出口目标选择行
            TargetSelectorRow(
                label = displayTargetLabel,
                title = displayTargetTitle,
                subtitle = displayTargetSubtitle,
                currentExitNodeName = displayCurrentExitNode,
                isCurrentExit = isCurrentExit,
                onClick = onOpenTargetPicker,
            )

            // 2. 代理服务未启动警示条
            if (!state.clashRunning) {
                Spacer(modifier = Modifier.height(10.dp))
                UnlockNoticeBanner(
                    text = stringResource(R.string.unlock_clash_not_running_hint),
                    accentColor = colors.delayMedium,
                    icon = Icons.Rounded.WarningAmber,
                )
            }

            // 3. 最近一次错误信息提示条
            if (!state.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                UnlockNoticeBanner(
                    text = state.lastError,
                    accentColor = colors.error,
                    icon = Icons.Rounded.ErrorOutline,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4. 汇总统计胶囊
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LiquidGlassPillBadge(
                    text = stringResource(R.string.unlock_summary_unlocked, unlockedCount),
                    tintColor = colors.delayFast,
                    contentColor = resolveSemanticPillForeground(colors.delayFast, isNight),
                )
                LiquidGlassPillBadge(
                    text = stringResource(R.string.unlock_summary_limited, limitedCount),
                    tintColor = colors.delayMedium,
                    contentColor = resolveSemanticPillForeground(colors.delayMedium, isNight),
                )
                LiquidGlassPillBadge(
                    text = stringResource(R.string.unlock_summary_unavailable, unavailableCount),
                    tintColor = colors.delaySlow,
                    contentColor = resolveSemanticPillForeground(colors.delaySlow, isNight),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 5. 主操作按钮：开始全部测试 / 停止测试
            if (isTesting) {
                LiquidCapsuleButton(
                    text = stringResource(R.string.unlock_stop_test),
                    icon = Icons.Rounded.Stop,
                    emphasized = false,
                    enabled = true,
                    tier = innerButtonTier,
                    onClick = onCancelCheck,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LiquidCapsuleButton(
                    text = stringResource(R.string.unlock_start_all),
                    icon = Icons.Rounded.PlayArrow,
                    emphasized = true,
                    enabled = state.clashRunning,
                    tier = innerButtonTier,
                    onClick = onStartCheckAll,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // 6. 活跃检测进度条（全部待测时显示不确定流动进度，有完成项后按比例展示确定进度）
            if (isTesting) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (progress != null) {
                        stringResource(R.string.unlock_checking_progress, completedCount, totalCount)
                    } else {
                        stringResource(R.string.unlock_checking_in_progress)
                    },
                    color = colors.textSecondary,
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                LiquidGlassProgressBar(
                    progress = progress,
                    height = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * 顶部大卡内的当前测试目标可点击行，点击弹出节点选择 BottomSheet。
 */
@Composable
private fun TargetSelectorRow(
    label: String,
    title: String,
    subtitle: String,
    currentExitNodeName: String,
    isCurrentExit: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val interactionSource = remember { MutableInteractionSource() }

    val rowBg = when {
        isGlassOff -> colors.surfaceVariant
        isNight -> Color.White.copy(alpha = 0.06f)
        else -> Color(0xFF0F172A).copy(alpha = 0.045f)
    }
    val rowBorder = when {
        isGlassOff -> colors.cardBorder
        isNight -> Color.White.copy(alpha = 0.14f)
        else -> Color(0xFF0F172A).copy(alpha = 0.08f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(TargetSelectorShape)
            .background(rowBg)
            .border(width = 0.75.dp, color = rowBorder, shape = TargetSelectorShape)
            .liquidPressHighlight(interactionSource, TargetSelectorShape)
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidIconBadge(
            icon = if (isCurrentExit) Icons.Rounded.Public else Icons.Rounded.Dns,
            contentDescription = stringResource(R.string.unlock_target_label),
            size = 36.dp,
            glyphScale = 0.54f,
            tone = LiquidBadgeTone.Primary,
            shape = LiquidBadgeShape.Squircle,
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (currentExitNodeName.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = colors.primary.copy(alpha = 0.78f),
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = currentExitNodeName,
                        color = colors.textPrimary.copy(alpha = 0.86f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = if (isCurrentExit) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.unlock_target_sheet_title),
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * 紧凑语义提示条（用于未启动代理服务警示与异常报错展示）。
 */
@Composable
private fun UnlockNoticeBanner(
    text: String,
    accentColor: Color,
    icon: ImageVector,
) {
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val foreground = resolveSemanticPillForeground(accentColor, isNight)
    val bgColor = accentColor.copy(alpha = if (isGlassOff) 0.14f else if (isNight) 0.16f else 0.10f)
    val borderColor = accentColor.copy(alpha = if (isNight) 0.36f else 0.28f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BannerNoticeShape)
            .background(bgColor)
            .border(width = 0.75.dp, color = borderColor, shape = BannerNoticeShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = foreground,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 单个流媒体 / AI 平台检测结果卡片（严格使用 [LightweightGlassCard] 保障 120Hz 流畅滚动）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlockPlatformResultCard(
    item: UnlockItem,
    isLoading: Boolean,
    recheckEnabled: Boolean,
    onRecheckClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val displayName = resolvePlatformDisplayName(item)
    val statusPresentation = resolveStatusPresentation(item.status, isNight)
    val regionBadgeText = remember(item.region) {
        item.region?.let(::formatRegionWithFlag)?.takeIf { it.isNotEmpty() }
    }
    val formattedTime = remember(item.checkTime) {
        formatCheckTime(item.checkTime)
    }

    LightweightGlassCard(
        shape = PlatformCardShape,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 68.dp)
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = displayName,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 20.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (formattedTime.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formattedTime,
                            color = colors.textSecondary,
                            style = TextStyle(
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LiquidGlassPillBadge(
                        text = statusPresentation.label,
                        tintColor = statusPresentation.tintColor,
                        contentColor = statusPresentation.contentColor,
                    )

                    if (regionBadgeText != null) {
                        LiquidGlassPillBadge(
                            text = regionBadgeText,
                            tintColor = Color.Unspecified,
                            contentColor = colors.textPrimary,
                        )
                    }
                }

                val detailText = item.detail?.takeIf { it.isNotBlank() }
                if (detailText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = detailText,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            LiquidGlassVerticalDivider()

            Spacer(modifier = Modifier.width(8.dp))

            LiquidGlassCircleActionButton(
                onClick = onRecheckClick,
                enabled = recheckEnabled,
                size = 38.dp,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_sync),
                        contentDescription = stringResource(R.string.unlock_recheck_single),
                        tint = colors.primary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

/**
 * 测试目标选择底部弹窗内容：
 * - 顶部提供关键词搜索过滤；
 * - 列表全部使用 [LightweightGlassCard] 展示「当前出口」与策略组节点；
 * - 弹窗内按钮严格使用 `Lightweight` / `Off` 渲染档位，避免与模态面板叠加离屏折射。
 */
@Composable
private fun UnlockTargetPickerSheetContent(
    targets: List<UnlockTestTargetOption>,
    selectedProxyName: String?,
    tunnelModeLabel: String,
    currentExitNodeName: String,
    onSelectTarget: (proxyName: String?) -> Unit,
    onRefreshTargets: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val configuration = LocalConfiguration.current

    var searchQuery by remember { mutableStateOf("") }
    val currentExitLabel = stringResource(R.string.unlock_target_current_exit)
    val currentExitDesc = stringResource(R.string.unlock_target_current_exit_desc)

    val allOptions = remember(
        targets,
        currentExitLabel,
        currentExitDesc,
        tunnelModeLabel,
        currentExitNodeName,
    ) {
        val hasCurrentExit = targets.any { it.proxyName == null }
        if (hasCurrentExit) {
            targets
        } else {
            val defaultSubtitle = when {
                currentExitNodeName.isNotBlank() && tunnelModeLabel.isNotBlank() ->
                    "$currentExitNodeName · $tunnelModeLabel"
                currentExitNodeName.isNotBlank() ->
                    currentExitNodeName
                tunnelModeLabel.isNotBlank() ->
                    "$tunnelModeLabel · $currentExitDesc"
                else ->
                    currentExitDesc
            }
            listOf(
                UnlockTestTargetOption(
                    proxyName = null,
                    groupName = null,
                    label = currentExitLabel,
                    subtitle = defaultSubtitle,
                )
            ) + targets
        }
    }

    val trimmedQuery = searchQuery.trim()
    val filteredOptions = remember(allOptions, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            allOptions
        } else {
            allOptions.filter { option ->
                option.label.contains(trimmedQuery, ignoreCase = true) ||
                    (option.proxyName?.contains(trimmedQuery, ignoreCase = true) == true) ||
                    (option.groupName?.contains(trimmedQuery, ignoreCase = true) == true) ||
                    (option.subtitle?.contains(trimmedQuery, ignoreCase = true) == true)
            }
        }
    }

    val maxListHeight = (configuration.screenHeightDp.dp * 0.46f).coerceIn(200.dp, 400.dp)

    LiquidGlassTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = stringResource(R.string.unlock_target_search_hint),
        singleLine = true,
        trailingContent = if (searchQuery.isNotEmpty()) {
            {
                LiquidIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.unlock_clear_search),
                    onClick = { searchQuery = "" },
                    size = 32.dp,
                    iconSize = 18.dp,
                    useGlassBackground = false,
                )
            }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
    )

    Spacer(modifier = Modifier.height(12.dp))

    if (filteredOptions.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.unlock_target_search_empty),
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxListHeight),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(
                items = filteredOptions,
                key = { index, option ->
                    "${option.proxyName ?: "__current_exit__"}:${option.groupName.orEmpty()}:$index"
                },
                contentType = { _, _ -> "target_option" },
            ) { _, option ->
                val isSelected = option.proxyName == selectedProxyName
                val secondaryText = remember(option.groupName, option.subtitle) {
                    buildList {
                        option.groupName?.takeIf { it.isNotBlank() }?.let(::add)
                        option.subtitle?.takeIf { it.isNotBlank() }?.let(::add)
                    }.joinToString(" · ")
                }

                LightweightGlassCard(
                    selected = isSelected,
                    shape = TargetOptionCardShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    onClick = { onSelectTarget(option.proxyName) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (option.proxyName == null) {
                                Icons.Rounded.Public
                            } else {
                                Icons.Rounded.Dns
                            },
                            contentDescription = null,
                            tint = if (isSelected) colors.primary else colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label.ifBlank { option.proxyName ?: currentExitLabel },
                                color = colors.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (secondaryText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = secondaryText,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        LiquidGlassRadioIndicator(selected = isSelected)
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidCapsuleButton(
            text = stringResource(R.string.unlock_target_refresh),
            icon = Icons.Rounded.Refresh,
            emphasized = false,
            onClick = onRefreshTargets,
        )
        LiquidCapsuleButton(
            text = stringResource(R.string.close),
            emphasized = true,
            onClick = onClose,
        )
    }
}

private data class StatusBadgePresentation(
    val label: String,
    val tintColor: Color,
    val contentColor: Color,
)

@Composable
private fun resolveStatusPresentation(
    status: UnlockItem.Status,
    isNight: Boolean,
): StatusBadgePresentation {
    val colors = ClashLiquidTheme.colors
    return when (status) {
        UnlockItem.Status.Yes -> StatusBadgePresentation(
            label = stringResource(R.string.unlock_status_yes),
            tintColor = colors.delayFast,
            contentColor = resolveSemanticPillForeground(colors.delayFast, isNight),
        )

        UnlockItem.Status.OriginalsOnly -> StatusBadgePresentation(
            label = stringResource(R.string.unlock_status_originals_only),
            tintColor = colors.delayMedium,
            contentColor = resolveSemanticPillForeground(colors.delayMedium, isNight),
        )

        UnlockItem.Status.Soon -> StatusBadgePresentation(
            label = stringResource(R.string.unlock_status_soon),
            tintColor = colors.delayMedium,
            contentColor = resolveSemanticPillForeground(colors.delayMedium, isNight),
        )

        UnlockItem.Status.No -> StatusBadgePresentation(
            label = stringResource(R.string.unlock_status_no),
            tintColor = colors.delaySlow,
            contentColor = resolveSemanticPillForeground(colors.delaySlow, isNight),
        )

        UnlockItem.Status.Failed -> StatusBadgePresentation(
            label = stringResource(R.string.unlock_status_failed),
            tintColor = colors.delaySlow,
            contentColor = resolveSemanticPillForeground(colors.delaySlow, isNight),
        )

        UnlockItem.Status.Pending -> StatusBadgePresentation(
            label = stringResource(R.string.unlock_status_pending),
            tintColor = if (isNight) Color(0xFF94A3B8) else Color(0xFF64748B),
            contentColor = colors.textSecondary,
        )
    }
}

/**
 * 暗夜模式轻微向白色提亮语义前景文字，确保深色玻璃底上保持清晰对比度；日间直接使用高对比语义色。
 */
private fun resolveSemanticPillForeground(
    semanticColor: Color,
    isNight: Boolean,
): Color {
    return if (isNight) {
        lerp(semanticColor, Color.White, 0.22f)
    } else {
        semanticColor
    }
}

/**
 * 根据平台 ID 返回本地化展示名称；遇到未知扩展平台时回落为原始 `item.name`。
 */
@Composable
private fun resolvePlatformDisplayName(item: UnlockItem): String {
    return when (item.id) {
        UnlockItem.ID_NETFLIX -> stringResource(R.string.unlock_platform_netflix)
        UnlockItem.ID_YOUTUBE -> stringResource(R.string.unlock_platform_youtube)
        UnlockItem.ID_DISNEY_PLUS -> stringResource(R.string.unlock_platform_disney_plus)
        UnlockItem.ID_CHATGPT -> stringResource(R.string.unlock_platform_chatgpt)
        UnlockItem.ID_GEMINI -> stringResource(R.string.unlock_platform_gemini)
        UnlockItem.ID_CLAUDE -> stringResource(R.string.unlock_platform_claude)
        UnlockItem.ID_TIKTOK -> stringResource(R.string.unlock_platform_tiktok)
        UnlockItem.ID_SPOTIFY -> stringResource(R.string.unlock_platform_spotify)
        UnlockItem.ID_BILIBILI_HK_MC_TW -> stringResource(R.string.unlock_platform_bilibili_hk_mc_tw)
        else -> item.name.ifBlank { item.id }
    }
}

/**
 * 将两位 ASCII 国家/地区码转换为「国旗 Emoji + 大写地区码」（如 `US` -> `🇺🇸 US`）；
 * 3 位码或其他非法格式直接返回裁剪后的原文。
 */
internal fun formatRegionWithFlag(rawRegion: String): String {
    val trimmed = rawRegion.trim()
    if (trimmed.isEmpty()) return ""
    val upper = trimmed.uppercase(Locale.ROOT)
    if (upper.length == 2 && upper[0] in 'A'..'Z' && upper[1] in 'A'..'Z') {
        val firstIndicator = 0x1F1E6 + (upper[0] - 'A')
        val secondIndicator = 0x1F1E6 + (upper[1] - 'A')
        val flag = String(Character.toChars(firstIndicator)) + String(Character.toChars(secondIndicator))
        return "$flag $upper"
    }
    return trimmed
}

/**
 * 将检测时间戳格式化为 `HH:mm:ss`；未检测（`<= 0`）返回空字符串。
 */
private fun formatCheckTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
}
