package com.github.kr328.clash.design.compose.screen.properties

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.preference.toComposeAnnotatedString
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.util.getHtml
import com.github.kr328.clash.service.model.Profile

/**
 * 可复用的 Compose “配置属性” 页面入口（供 [com.github.kr328.clash.design.PropertiesDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 顶栏右侧支持保存图标与提交进度指示器无缝切换；
 * - 完整保留 `tips_properties` HTML 富文本、4 个可编辑属性行（含 `File`/`External` 启用规则）与“浏览文件”入口；
 * - 适配 `WindowInsets.safeDrawing` 与 TV/D-Pad 焦点导航。
 */
@Composable
fun PropertiesScreen(
    profile: Profile?,
    processing: Boolean,
    onBackClick: () -> Unit,
    onCommitClick: () -> Unit,
    onEditNameClick: () -> Unit,
    onEditUrlClick: () -> Unit,
    onEditAgeSecretKeyClick: () -> Unit,
    onEditIntervalClick: () -> Unit,
    onBrowseFilesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 28.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    val tipsText = remember(context) {
        context.getHtml(R.string.tips_properties).toComposeAnnotatedString()
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (profile != null) {
            val isFileProfile = profile.type == Profile.Type.File
            val isExternalProfile = profile.type == Profile.Type.External
            val intervalText = if (profile.interval == 0L) {
                stringResource(R.string.disabled)
            } else {
                stringResource(R.string.format_minutes, profile.interval / 1000L / 60L)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = startInset + 16.dp,
                        end = endInset + 16.dp,
                        top = topBarClearance + 8.dp,
                        bottom = bottomClearance,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // HTML 提示横幅
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tipsText,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            ),
                        )
                    }
                }

                // 4 项配置属性卡片
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        PropertyFieldRow(
                            iconRes = R.drawable.ic_outline_label,
                            title = stringResource(R.string.name),
                            value = profile.name.takeIf { it.isNotEmpty() },
                            placeholder = stringResource(R.string.profile_name),
                            enabled = !processing,
                            showChevron = true,
                            onClick = onEditNameClick,
                        )
                        PropertyRowDivider()
                        PropertyFieldRow(
                            iconRes = R.drawable.ic_outline_inbox,
                            title = stringResource(R.string.url),
                            value = profile.source.takeIf { it.isNotEmpty() },
                            placeholder = stringResource(R.string.accept_http_content),
                            enabled = !processing && !isFileProfile,
                            showChevron = !isExternalProfile && !isFileProfile,
                            onClick = onEditUrlClick,
                        )
                        PropertyRowDivider()
                        PropertyFieldRow(
                            iconRes = R.drawable.ic_baseline_key,
                            title = stringResource(R.string.age_secret_key),
                            value = profile.ageSecretKey?.takeIf { it.isNotEmpty() },
                            placeholder = stringResource(R.string.age_secret_key_hint),
                            enabled = !processing,
                            showChevron = true,
                            onClick = onEditAgeSecretKeyClick,
                        )
                        PropertyRowDivider()
                        PropertyFieldRow(
                            iconRes = R.drawable.ic_outline_update,
                            title = stringResource(R.string.auto_update),
                            value = intervalText,
                            placeholder = stringResource(R.string.at_least_15_minutes),
                            enabled = !processing && !isFileProfile,
                            showChevron = !isFileProfile,
                            onClick = onEditIntervalClick,
                        )
                    }
                }

                // 浏览配置文件入口卡片
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PropertyFieldRow(
                        iconRes = R.drawable.ic_outline_folder,
                        title = stringResource(R.string.browse_files),
                        value = stringResource(R.string.browse_configuration_providers),
                        placeholder = "",
                        enabled = !processing,
                        showChevron = true,
                        onClick = onBrowseFilesClick,
                    )
                }
            }
        }

        LiquidTopBar(
            title = stringResource(R.string.profile),
            onBackClick = onBackClick,
            actions = {
                if (processing) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    LiquidIconButton(
                        icon = Icons.Rounded.Save,
                        contentDescription = stringResource(R.string.save),
                        onClick = onCommitClick,
                        enabled = profile != null,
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
private fun PropertyRowDivider() {
    val colors = ClashLiquidTheme.colors
    HorizontalDivider(
        thickness = 0.75.dp,
        color = colors.cardBorder.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
    )
}

@Composable
private fun PropertyFieldRow(
    @DrawableRes iconRes: Int,
    title: String,
    value: String?,
    placeholder: String,
    enabled: Boolean,
    showChevron: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val displayText = if (!value.isNullOrEmpty()) value else placeholder
    val isPlaceholder = value.isNullOrEmpty()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 62.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.33f }
            .then(
                if (enabled) {
                    Modifier
                        .focusable()
                        .clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidIconBadge(
            painter = painterResource(iconRes),
            size = 34.dp,
            glyphScale = 0.56f,
            tone = LiquidBadgeTone.Primary,
            shape = LiquidBadgeShape.Squircle,
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 20.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (displayText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = displayText,
                    color = if (isPlaceholder) {
                        colors.textSecondary.copy(alpha = 0.72f)
                    } else {
                        colors.textSecondary
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (showChevron) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
