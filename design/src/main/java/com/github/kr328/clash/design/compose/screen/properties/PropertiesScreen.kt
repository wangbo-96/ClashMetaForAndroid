package com.github.kr328.clash.design.compose.screen.properties

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.rememberScrollState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassDivider
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.preference.toComposeAnnotatedString
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.util.getHtml
import com.github.kr328.clash.service.model.Profile
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val PropertiesContentMaxWidth = 680.dp

/**
 * 可复用的 Compose “配置属性” 页面入口（供 [com.github.kr328.clash.design.PropertiesDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 顶栏右侧支持保存图标与提交进度指示器无缝切换，新建模式（[fromCreate]）底部额外展示醒目“保存并应用”主按钮；
 * - 完整保留 `tips_properties` HTML 富文本、4 个可编辑属性行（`External` 类型 URL 支持点击复制并弹 Toast 提示）与“浏览文件”入口；
 * - 适配宽屏最大内容宽度（680dp）、`WindowInsets.safeDrawing` 与 TV/D-Pad 焦点导航。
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
    fromCreate: Boolean = false,
) {
    val colors = ClashLiquidTheme.colors
    val context = LocalContext.current
    val toastHostState = LocalLiquidToastHostState.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 28.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    val tipsText = remember(context) {
        context.getHtml(R.string.tips_properties).toComposeAnnotatedString()
    }

    // 采集滚动表单层，供悬浮液态顶栏实时折射下方三张玻璃卡
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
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
            if (profile != null) {
                val isFileProfile = profile.type == Profile.Type.File
                val isExternalProfile = profile.type == Profile.Type.External
                val canCopyExternalUrl = isExternalProfile && profile.source.isNotEmpty()
                val intervalText = if (profile.interval == 0L) {
                    stringResource(R.string.disabled)
                } else {
                    stringResource(R.string.format_minutes, profile.interval / 1000L / 60L)
                }
                val maskedAgeKey = remember(profile.ageSecretKey) {
                    maskAgeSecretKey(profile.ageSecretKey)
                }
                val groupCardShape = ContinuousRoundedCornerShape(22.dp)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = PropertiesContentMaxWidth)
                            .fillMaxWidth()
                            .padding(
                                start = startInset + 16.dp,
                                end = endInset + 16.dp,
                                top = topBarClearance + 8.dp,
                                bottom = bottomClearance,
                            ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // HTML 提示横幅
                        LiquidGlassCard(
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
                        LiquidGlassCard(
                            shape = groupCardShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(groupCardShape),
                            ) {
                                PropertyFieldRow(
                                    iconRes = R.drawable.ic_outline_label,
                                    title = stringResource(R.string.name),
                                    value = profile.name.takeIf { it.isNotEmpty() },
                                    placeholder = stringResource(R.string.profile_name),
                                    enabled = !processing,
                                    showChevron = true,
                                    highlightShape = ContinuousRoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                                    onClick = onEditNameClick,
                                )
                                PropertyRowDivider()
                                PropertyFieldRow(
                                    iconRes = R.drawable.ic_outline_inbox,
                                    title = stringResource(R.string.url),
                                    value = profile.source.takeIf { it.isNotEmpty() },
                                    placeholder = stringResource(R.string.accept_http_content),
                                    enabled = !processing && !isFileProfile && (!isExternalProfile || profile.source.isNotEmpty()),
                                    showChevron = !isExternalProfile && !isFileProfile,
                                    trailingIcon = if (canCopyExternalUrl) Icons.Rounded.ContentCopy else null,
                                    onClick = {
                                        if (isExternalProfile) {
                                            // 外部配置的 URL 不支持编辑，点击改为复制到剪贴板并给出明确提示
                                            val copied = runCatching {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                clipboard?.setPrimaryClip(ClipData.newPlainText(profile.name, profile.source))
                                                clipboard != null
                                            }.getOrDefault(false)
                                            if (copied) {
                                                toastHostState.enqueue(context.getString(R.string.profile_url_copied))
                                            }
                                        } else {
                                            onEditUrlClick()
                                        }
                                    },
                                )
                                PropertyRowDivider()
                                PropertyFieldRow(
                                    iconRes = R.drawable.ic_baseline_key,
                                    title = stringResource(R.string.age_secret_key),
                                    value = maskedAgeKey,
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
                                    highlightShape = ContinuousRoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
                                    onClick = onEditIntervalClick,
                                )
                            }
                        }

                        // 浏览配置文件入口卡片
                        LiquidGlassCard(
                            shape = groupCardShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(groupCardShape),
                            ) {
                                PropertyFieldRow(
                                    iconRes = R.drawable.ic_outline_folder,
                                    title = stringResource(R.string.browse_files),
                                    value = stringResource(R.string.browse_configuration_providers),
                                    placeholder = "",
                                    enabled = !processing,
                                    showChevron = true,
                                    highlightShape = groupCardShape,
                                    onClick = onBrowseFilesClick,
                                )
                            }
                        }

                        // 新建配置流程在表单底部提供清晰主操作按钮，降低扫码/导入后漏点顶栏保存而误丢数据的风险
                        if (fromCreate) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LiquidCapsuleButton(
                                text = stringResource(R.string.save_and_apply),
                                icon = Icons.Rounded.Check,
                                onClick = onCommitClick,
                                enabled = !processing,
                                emphasized = true,
                                backdrop = wallBackdrop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 50.dp),
                            )
                        }
                    }
                }
            } else {
                // 配置正在从服务异步加载期间展示居中加载态，避免闪现空白壁纸
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = startInset + 24.dp,
                            end = endInset + 24.dp,
                            top = topBarClearance,
                            bottom = bottomClearance,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidGlassCard(
                        shape = ContinuousRoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 2.4.dp,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.loading),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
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
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

@Composable
private fun PropertyRowDivider() {
    LiquidGlassDivider(
        horizontalPadding = 0.dp,
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
    )
}

/**
 * 脱敏展示 Age 私钥摘要，避免敏感私钥在属性页直接明文暴露（点击编辑时仍读取原始值）。
 */
private fun maskAgeSecretKey(secretKey: String?): String? {
    val trimmed = secretKey?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val prefix = "AGE-SECRET-KEY-"
    if (trimmed.length <= prefix.length + 6) {
        return "••••••••"
    }
    val tail = trimmed.takeLast(4)
    return if (trimmed.startsWith(prefix, ignoreCase = true)) {
        "${trimmed.take(prefix.length)}••••••$tail"
    } else {
        "${trimmed.take(4)}••••••$tail"
    }
}

@Composable
private fun PropertyFieldRow(
    @DrawableRes iconRes: Int,
    title: String,
    value: String?,
    placeholder: String,
    enabled: Boolean,
    showChevron: Boolean,
    trailingIcon: ImageVector? = null,
    highlightShape: Shape = RectangleShape,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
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
                        .liquidPressHighlight(
                            interactionSource = interactionSource,
                            shape = highlightShape,
                        )
                        .focusable(interactionSource = interactionSource)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                        )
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

        val resolvedTrailingIcon = when {
            trailingIcon != null -> trailingIcon
            showChevron -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
            else -> null
        }
        if (resolvedTrailingIcon != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = resolvedTrailingIcon,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
