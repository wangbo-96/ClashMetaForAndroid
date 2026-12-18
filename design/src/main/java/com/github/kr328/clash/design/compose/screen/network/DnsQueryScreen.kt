package com.github.kr328.clash.design.compose.screen.network

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.model.DnsAnswer
import com.github.kr328.clash.core.model.DnsQueryResult
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassPillBadge
import com.github.kr328.clash.design.compose.components.LiquidGlassProgressBar
import com.github.kr328.clash.design.compose.components.LiquidGlassTextField
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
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
import java.util.Locale

private val DnsQueryMaxWidth = 720.dp
private val DnsControlCardShape = ContinuousRoundedCornerShape(22.dp)
private val DnsResultCardShape = ContinuousRoundedCornerShape(18.dp)

/**
 * 内置 DNS 查询诊断支持的记录类型清单。
 */
val SupportedDnsRecordTypes: List<String> = listOf("A", "AAAA", "CNAME", "HTTPS", "TXT", "MX")

/**
 * 内置 DNS 查询诊断页面不可变界面状态。
 */
@Immutable
data class DnsQueryUiState(
    val clashRunning: Boolean = false,
    val domainInput: String = "",
    val selectedRecordType: String = "A",
    val domainError: Boolean = false,
    val isQuerying: Boolean = false,
    val result: DnsQueryResult? = null,
)

/**
 * 内置 DNS 查询诊断页面交互回调集合。
 */
@Immutable
data class DnsQueryScreenActions(
    val onBack: () -> Unit,
    val onDomainChange: (String) -> Unit,
    val onClearDomain: () -> Unit,
    val onSelectRecordType: (String) -> Unit,
    val onSubmitQuery: () -> Unit,
    val onCopyAnswer: (DnsAnswer) -> Unit,
)

/**
 * 内置 DNS 查询诊断页面（iOS 26 Liquid Glass 设计规范）：
 * - 顶部查询表单卡使用单张 [LiquidGlassCard]，支持预填域名、清除按钮、记录类型胶囊选择及键盘 Done 触发查询；
 * - 结果状态卡片与所有解析记录条目严格使用 [LightweightGlassCard]，点击或长按任意记录即可一键复制。
 */
@Composable
fun DnsQueryScreen(
    state: DnsQueryUiState,
    actions: DnsQueryScreenActions,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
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

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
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
                start = startInset + 16.dp,
                end = endInset + 16.dp,
                top = topBarClearance + 8.dp,
                bottom = bottomClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(
                key = "dns_query_form_card",
                contentType = "query_form",
            ) {
                DnsQueryInputCard(
                    state = state,
                    actions = actions,
                    modifier = Modifier
                        .widthIn(max = DnsQueryMaxWidth)
                        .fillMaxWidth(),
                )
            }

            val result = state.result
            if (result == null) {
                if (!state.isQuerying) {
                    item(
                        key = "dns_query_idle",
                        contentType = "idle_hint",
                    ) {
                        DnsQueryIdleHintCard(
                            modifier = Modifier
                                .widthIn(max = DnsQueryMaxWidth)
                                .fillMaxWidth(),
                        )
                    }
                }
            } else {
                item(
                    key = "dns_query_status_card",
                    contentType = "status_card",
                ) {
                    DnsQueryStatusCard(
                        result = result,
                        modifier = Modifier
                            .widthIn(max = DnsQueryMaxWidth)
                            .fillMaxWidth(),
                    )
                }

                if (result.answers.isNotEmpty()) {
                    item(
                        key = "dns_query_answers_header",
                        contentType = "section_header",
                    ) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = DnsQueryMaxWidth)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.dns_query_answers_section),
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(R.string.dns_query_tap_to_copy_hint),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    itemsIndexed(
                        items = result.answers,
                        key = { index, answer -> "$index:${answer.name}:${answer.type}:${answer.data}" },
                        contentType = { _, _ -> "dns_answer" },
                    ) { _, answer ->
                        DnsAnswerRecordCard(
                            answer = answer,
                            onCopy = { actions.onCopyAnswer(answer) },
                            modifier = Modifier
                                .widthIn(max = DnsQueryMaxWidth)
                                .fillMaxWidth(),
                        )
                    }
                } else if (result.error.isNullOrBlank()) {
                    item(
                        key = "dns_query_answers_empty",
                        contentType = "answers_empty",
                    ) {
                        LightweightGlassCard(
                            shape = DnsResultCardShape,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
                            modifier = Modifier
                                .widthIn(max = DnsQueryMaxWidth)
                                .fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.dns_query_answers_empty),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = stringResource(R.string.dns_query_title),
                subtitle = stringResource(R.string.dns_query_subtitle),
                onBackClick = actions.onBack,
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(rootSafeInsets.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

/**
 * DNS 查询输入与控制卡片（整页唯一的 [LiquidGlassCard]）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DnsQueryInputCard(
    state: DnsQueryUiState,
    actions: DnsQueryScreenActions,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val focusManager = LocalFocusManager.current
    val glassTier = LocalGlassRenderTier.current
    val innerButtonTier = if (glassTier == GlassRenderTier.Off) {
        GlassRenderTier.Off
    } else {
        GlassRenderTier.Lightweight
    }

    LiquidGlassCard(
        modifier = modifier,
        shape = DnsControlCardShape,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!state.clashRunning) {
                NetworkNoticeBanner(
                    text = stringResource(R.string.dns_query_offline_hint),
                    accentColor = colors.delayMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            LiquidGlassTextField(
                value = state.domainInput,
                onValueChange = actions.onDomainChange,
                label = stringResource(R.string.dns_query_domain_label),
                placeholder = stringResource(R.string.dns_query_domain_placeholder),
                supportingText = if (state.domainError) {
                    stringResource(R.string.dns_query_invalid_domain)
                } else {
                    null
                },
                isError = state.domainError,
                singleLine = true,
                showPasteButton = state.domainInput.isEmpty(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        if (state.clashRunning && !state.isQuerying) {
                            actions.onSubmitQuery()
                        }
                    },
                ),
                trailingContent = if (state.domainInput.isNotEmpty()) {
                    {
                        LiquidIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.dns_query_clear_input),
                            onClick = actions.onClearDomain,
                            size = 36.dp,
                            iconSize = 18.dp,
                            tint = colors.textSecondary,
                            useGlassBackground = false,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.dns_query_record_type_label),
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                ),
                modifier = Modifier.padding(start = 4.dp),
            )

            Spacer(modifier = Modifier.height(4.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SupportedDnsRecordTypes.forEach { recordType ->
                    NetworkSelectableCapsuleChip(
                        text = recordType,
                        selected = state.selectedRecordType.equals(recordType, ignoreCase = true),
                        onClick = { actions.onSelectRecordType(recordType) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LiquidCapsuleButton(
                text = stringResource(
                    if (state.isQuerying) R.string.dns_query_button_querying else R.string.dns_query_button_start
                ),
                icon = if (state.isQuerying) null else Icons.Rounded.Search,
                emphasized = true,
                enabled = state.clashRunning && !state.isQuerying,
                tier = innerButtonTier,
                onClick = {
                    focusManager.clearFocus()
                    actions.onSubmitQuery()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            )

            if (state.isQuerying) {
                Spacer(modifier = Modifier.height(12.dp))
                LiquidGlassProgressBar(
                    progress = null,
                    height = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * 查询结果摘要状态卡：展示目标域名、响应状态码（NOERROR/NXDOMAIN 等）、耗时 ms、记录条数及脱敏错误信息。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DnsQueryStatusCard(
    result: DnsQueryResult,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val rcodeName = remember(result.status) { resolveDnsRcodeName(result.status) }
    val statusAccent = when {
        !result.error.isNullOrBlank() || result.status < 0 -> colors.error
        result.status == 0 -> colors.delayFast
        result.status == 3 -> colors.delayMedium
        else -> colors.error
    }
    val sanitizedError = remember(result.error) {
        result.error?.takeIf { it.isNotBlank() }?.let(::redactSensitiveText)
    }

    LightweightGlassCard(
        shape = DnsResultCardShape,
        contentPadding = PaddingValues(16.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "${result.name.ifBlank { "-" }} · ${result.queryType.uppercase(Locale.US)}",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LiquidGlassPillBadge(
                    text = "${stringResource(R.string.dns_query_result_status)}: $rcodeName",
                    tintColor = statusAccent,
                    contentColor = resolveNetworkSemanticForeground(statusAccent, isNight),
                )
                LiquidGlassPillBadge(
                    text = stringResource(R.string.dns_query_result_elapsed, result.elapsedMs.coerceAtLeast(0L)),
                    tintColor = Color.Unspecified,
                    contentColor = colors.textPrimary,
                    fontFamily = FontFamily.Monospace,
                )
                LiquidGlassPillBadge(
                    text = stringResource(R.string.dns_query_result_count, result.answers.size),
                    tintColor = Color.Unspecified,
                    contentColor = colors.textSecondary,
                )
            }

            if (sanitizedError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                NetworkNoticeBanner(
                    text = sanitizedError,
                    accentColor = colors.error,
                )
            }
        }
    }
}

/**
 * 单条 DNS 解析记录卡片（点击或长按一键复制记录数据，带 48dp 最小触控高度与触感反馈）。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun DnsAnswerRecordCard(
    answer: DnsAnswer,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val typeAccent = resolveDnsTypeAccent(answer.type, colors)

    LightweightGlassCard(
        shape = DnsResultCardShape,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .liquidPressHighlight(interactionSource, DnsResultCardShape)
                .focusable(interactionSource = interactionSource)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onCopy,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCopy()
                    },
                )
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LiquidGlassPillBadge(
                        text = answer.type.ifBlank { "-" }.uppercase(Locale.US),
                        tintColor = typeAccent,
                        contentColor = if (typeAccent != Color.Unspecified) {
                            resolveNetworkSemanticForeground(typeAccent, isNight)
                        } else {
                            colors.textPrimary
                        },
                    )
                    LiquidGlassPillBadge(
                        text = stringResource(R.string.dns_query_ttl_seconds, answer.ttl.coerceAtLeast(0)),
                        tintColor = Color.Unspecified,
                        contentColor = colors.textSecondary,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = answer.data.ifBlank { "-" },
                    color = colors.textPrimary,
                    style = TextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    ),
                )

                if (answer.name.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = answer.name,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.dns_query_copy_record),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DnsQueryIdleHintCard(
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    LightweightGlassCard(
        shape = DnsResultCardShape,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.Dns,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.dns_query_idle_hint),
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                ),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 将 DNS 协议整型 RCODE 映射为标准可读状态名。
 */
internal fun resolveDnsRcodeName(status: Int): String {
    return when (status) {
        0 -> "NOERROR"
        1 -> "FORMERR"
        2 -> "SERVFAIL"
        3 -> "NXDOMAIN"
        4 -> "NOTIMP"
        5 -> "REFUSED"
        else -> if (status < 0) "ERROR" else "RCODE $status"
    }
}

private fun resolveDnsTypeAccent(
    type: String,
    colors: com.github.kr328.clash.design.compose.theme.ClashExtendedColors,
): Color {
    return when (type.uppercase(Locale.US)) {
        "A", "AAAA" -> colors.delayFast
        "CNAME", "HTTPS" -> colors.delayMedium
        else -> Color.Unspecified
    }
}
