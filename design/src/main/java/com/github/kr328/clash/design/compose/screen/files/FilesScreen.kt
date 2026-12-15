package com.github.kr328.clash.design.compose.screen.files

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassCircleActionButton
import com.github.kr328.clash.design.compose.components.LiquidGlassDivider
import com.github.kr328.clash.design.compose.components.LiquidGlassVerticalDivider
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.File
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.toBytesString
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val FilesContentMaxWidth = 680.dp

/**
 * 文件管理顶部可点击路径面包屑的单级目录快照。
 */
@Immutable
data class FileBreadcrumbSegment(
    val id: String,
    val name: String,
)

private data class FileSheetAction(
    @DrawableRes val iconRes: Int,
    @StringRes val labelRes: Int,
    val danger: Boolean,
    val onClick: () -> Unit,
)

/**
 * 可复用的 Compose “配置文件浏览” 页面入口（供 [com.github.kr328.clash.design.FilesDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 顶栏下方展示可横向滚动与一键多级跳转的路径面包屑，让用户始终明确当前所在目录层级；
 * - 顶栏 `+` 按钮与空目录直达导入按钮仅在子目录（`!currentInBaseDir`）时显示；
 * - 列表项严格采用 [LightweightGlassCard]、680dp 宽屏最大阅读宽度与稳定 `key = { it.id }` 保护 120Hz 滚动性能；
 * - 右侧 `⋯` 按钮通过树内 [LocalLiquidModalHostState] 弹出液态玻璃底部操作抽屉，完整保留
 *   `Import` / `Export` / `Rename` / `Delete` 的原始可见性谓词。
 */
@Composable
fun FilesScreen(
    files: List<File>,
    currentInBaseDir: Boolean,
    configurationEditable: Boolean,
    currentTimeMs: Long,
    onBackClick: () -> Unit,
    onNewFileClick: () -> Unit,
    onOpenFile: (File) -> Unit,
    onOpenDirectory: (File) -> Unit,
    onImportFile: (File) -> Unit,
    onExportFile: (File) -> Unit,
    onRenameFile: (File) -> Unit,
    onDeleteFile: (File) -> Unit,
    modifier: Modifier = Modifier,
    breadcrumbs: List<FileBreadcrumbSegment> = emptyList(),
    onBreadcrumbClick: (Int) -> Unit = {},
) {
    val colors = ClashLiquidTheme.colors
    val modalHostState = LocalLiquidModalHostState.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val hasBreadcrumbs = breadcrumbs.isNotEmpty()
    val topBarClearance = safePadding.calculateTopPadding() + if (hasBreadcrumbs) 118.dp else 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    // 采集文件列表滚动层，供顶部悬浮液态栏实时折射下方内容
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    fun openFileActionsSheet(file: File) {
        val actions = buildList {
            if (!file.isDirectory && (!currentInBaseDir || configurationEditable)) {
                add(
                    FileSheetAction(
                        iconRes = R.drawable.ic_baseline_get_app,
                        labelRes = R.string.import_,
                        danger = false,
                        onClick = { onImportFile(file) },
                    )
                )
            }
            if (!file.isDirectory && file.size > 0L) {
                add(
                    FileSheetAction(
                        iconRes = R.drawable.ic_baseline_publish,
                        labelRes = R.string.export,
                        danger = false,
                        onClick = { onExportFile(file) },
                    )
                )
            }
            if (!currentInBaseDir) {
                add(
                    FileSheetAction(
                        iconRes = R.drawable.ic_baseline_edit,
                        labelRes = R.string.rename,
                        danger = false,
                        onClick = { onRenameFile(file) },
                    )
                )
                add(
                    FileSheetAction(
                        iconRes = R.drawable.ic_outline_delete,
                        labelRes = R.string.delete,
                        danger = true,
                        onClick = { onDeleteFile(file) },
                    )
                )
            }
        }
        if (actions.isEmpty()) return

        modalHostState.showBottomSheet(
            title = file.name,
            subtitle = if (file.isDirectory) null else file.size.toBytesString(),
        ) { dismiss ->
            Column(modifier = Modifier.fillMaxWidth()) {
                actions.forEachIndexed { index, action ->
                    FileActionSheetRow(
                        action = action,
                        onClick = {
                            dismiss()
                            action.onClick()
                        },
                    )
                    if (index < actions.lastIndex) {
                        LiquidGlassDivider(
                            horizontalPadding = 0.dp,
                            modifier = Modifier.padding(start = 52.dp, end = 6.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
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
            if (files.isEmpty()) {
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
                        shape = ContinuousRoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
                        modifier = Modifier.widthIn(max = 460.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LiquidIconBadge(
                                painter = painterResource(R.drawable.ic_outline_folder),
                                contentDescription = null,
                                size = 44.dp,
                                glyphScale = 0.52f,
                                tone = LiquidBadgeTone.Neutral,
                                shape = LiquidBadgeShape.Squircle,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.empty_list),
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            if (!currentInBaseDir) {
                                Spacer(modifier = Modifier.height(14.dp))
                                LiquidCapsuleButton(
                                    text = stringResource(R.string.files_import_new),
                                    icon = Icons.Rounded.Add,
                                    onClick = onNewFileClick,
                                    emphasized = false,
                                    backdrop = wallBackdrop,
                                )
                            }
                        }
                    }
                }
            } else {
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
                    items(
                        items = files,
                        key = { it.id },
                    ) { file ->
                        val hasMenuActions = (!file.isDirectory && (!currentInBaseDir || configurationEditable)) ||
                            (!file.isDirectory && file.size > 0L) ||
                            !currentInBaseDir

                        FileRowCard(
                            file = file,
                            currentTimeMs = currentTimeMs,
                            showMenuButton = hasMenuActions,
                            onOpenClick = {
                                if (file.isDirectory) {
                                    onOpenDirectory(file)
                                } else {
                                    onOpenFile(file)
                                }
                            },
                            onMoreClick = { openFileActionsSheet(file) },
                            modifier = Modifier
                                .widthIn(max = FilesContentMaxWidth)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
                LiquidTopBar(
                    title = stringResource(R.string.files),
                    onBackClick = onBackClick,
                    actions = {
                        if (!currentInBaseDir) {
                            LiquidIconButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string._new),
                                onClick = onNewFileClick,
                                size = 40.dp,
                                useGlassBackground = false,
                            )
                        }
                    },
                    backdrop = topBarBackdrop,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                )
            }

            if (hasBreadcrumbs) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FileBreadcrumbBar(
                        breadcrumbs = breadcrumbs,
                        onBreadcrumbClick = onBreadcrumbClick,
                        modifier = Modifier
                            .widthIn(max = FilesContentMaxWidth)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * 水平可滚动目录面包屑栏：展示从根目录到当前子目录的完整层级，支持单击任意上级目录直接返回。
 */
@Composable
private fun FileBreadcrumbBar(
    breadcrumbs: List<FileBreadcrumbSegment>,
    onBreadcrumbClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val scrollState = rememberScrollState()

    // 进入更深子目录时自动滚到最右侧，确保当前目录始终可见
    LaunchedEffect(breadcrumbs.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            breadcrumbs.forEachIndexed { index, segment ->
                val isCurrent = index == breadcrumbs.lastIndex
                val chipShape = ContinuousRoundedCornerShape(10.dp)
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 34.dp)
                        .clip(chipShape)
                        .then(
                            if (!isCurrent) {
                                Modifier
                                    .liquidPressHighlight(
                                        interactionSource = interactionSource,
                                        shape = chipShape,
                                    )
                                    .focusable(interactionSource = interactionSource)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { onBreadcrumbClick(index) },
                                    )
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = segment.name,
                        color = if (isCurrent) colors.textPrimary else colors.textSecondary,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!isCurrent) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FileRowCard(
    file: File,
    currentTimeMs: Long,
    showMenuButton: Boolean,
    onOpenClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val context = LocalContext.current
    val sizeText = remember(file.size, file.isDirectory) {
        if (file.isDirectory) "" else file.size.toBytesString()
    }
    val elapsedText = remember(currentTimeMs, file.lastModified, file.isDirectory, context) {
        if (file.isDirectory) {
            ""
        } else {
            (currentTimeMs - file.lastModified).coerceAtLeast(0L).elapsedIntervalString(context)
        }
    }

    val interactionSource = remember { MutableInteractionSource() }

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(18.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 66.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 66.dp)
                    .liquidPressHighlight(interactionSource = interactionSource)
                    .focusable(interactionSource = interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenClick,
                    )
                    .padding(
                        start = 14.dp,
                        end = if (showMenuButton) 10.dp else 16.dp,
                        top = 12.dp,
                        bottom = 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidIconBadge(
                    painter = painterResource(
                        if (file.isDirectory) R.drawable.ic_outline_folder else R.drawable.ic_outline_article
                    ),
                    size = 38.dp,
                    glyphScale = 0.54f,
                    tone = if (file.isDirectory) LiquidBadgeTone.Primary else LiquidBadgeTone.Neutral,
                    shape = LiquidBadgeShape.Squircle,
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = file.name,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 20.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!file.isDirectory) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sizeText,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!file.isDirectory && elapsedText.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = elapsedText,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        maxLines = 1,
                    )
                }
            }

            if (showMenuButton) {
                LiquidGlassVerticalDivider()

                LiquidGlassCircleActionButton(
                    onClick = onMoreClick,
                    size = 38.dp,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.more),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FileActionSheetRow(
    action: FileSheetAction,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val rowShape = ContinuousRoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .clip(rowShape)
            .liquidPressHighlight(
                interactionSource = interactionSource,
                shape = rowShape,
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidIconBadge(
            painter = painterResource(action.iconRes),
            size = 34.dp,
            glyphScale = 0.54f,
            tone = if (action.danger) LiquidBadgeTone.Danger else LiquidBadgeTone.Primary,
            shape = LiquidBadgeShape.Squircle,
        )

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = stringResource(action.labelRes),
            color = if (action.danger) colors.error else colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
