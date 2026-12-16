package com.github.kr328.clash.design.compose.screen.files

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuDivider
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuHeader
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuItem
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuOverlay
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassCircleActionButton
import com.github.kr328.clash.design.compose.components.LiquidGlassVerticalDivider
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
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

/**
 * 判断文件条目在当前目录层级与编辑权限下是否存在可展示的菜单操作。
 */
private fun hasFileMenuActions(
    file: File,
    currentInBaseDir: Boolean,
    configurationEditable: Boolean,
): Boolean {
    val canImport = !file.isDirectory && (!currentInBaseDir || configurationEditable)
    val canExport = !file.isDirectory && file.size > 0L
    val canModify = !currentInBaseDir
    return canImport || canExport || canModify
}

/**
 * 可复用的 Compose “配置文件浏览” 页面入口（供 [com.github.kr328.clash.design.FilesDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 顶栏下方展示可横向滚动与一键多级跳转的路径面包屑，让用户始终明确当前所在目录层级；
 * - 顶栏 `+` 按钮与空目录直达导入按钮仅在子目录（`!currentInBaseDir`）时显示；
 * - 列表项严格采用 [LightweightGlassCard]、680dp 宽屏最大阅读宽度与稳定 `key = { it.id }` 保护 120Hz 滚动性能；
 * - 右侧 `⋯` 按钮通过 Layer 3 [LiquidAnchoredMenuOverlay] 弹出锚点液态玻璃悬浮菜单，完整保留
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

    // 单行「⋯」操作菜单状态：仅记录文件 ID 与锚点矩形，渲染时动态读取最新文件快照
    var activeFileMenu by remember { mutableStateOf<Pair<String, Rect>?>(null) }
    val activeMenuFile = remember(activeFileMenu, files, currentInBaseDir, configurationEditable) {
        val targetId = activeFileMenu?.first ?: return@remember null
        files.firstOrNull { it.id == targetId }?.takeIf {
            hasFileMenuActions(it, currentInBaseDir, configurationEditable)
        }
    }

    // 若当前展开菜单对应的文件被删除、切换目录或已无可用操作，自动收起菜单
    LaunchedEffect(activeFileMenu, activeMenuFile) {
        if (activeFileMenu != null && activeMenuFile == null) {
            activeFileMenu = null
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
                        val hasMenuActions = hasFileMenuActions(
                            file = file,
                            currentInBaseDir = currentInBaseDir,
                            configurationEditable = configurationEditable,
                        )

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
                            onMoreClick = { anchorBounds ->
                                if (hasMenuActions) {
                                    activeFileMenu = file.id to anchorBounds
                                }
                            },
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

        // 文件条目「⋯」锚点液态玻璃悬浮操作菜单（经由 Layer 3 渲染，靠近底部自动向上翻转）
        FileItemMenuOverlay(
            file = activeMenuFile,
            currentInBaseDir = currentInBaseDir,
            configurationEditable = configurationEditable,
            anchorBounds = activeFileMenu?.second,
            onDismiss = { activeFileMenu = null },
            onImportFile = onImportFile,
            onExportFile = onExportFile,
            onRenameFile = onRenameFile,
            onDeleteFile = onDeleteFile,
        )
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
    onMoreClick: (Rect) -> Unit,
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

                var moreButtonBounds by remember { mutableStateOf(Rect.Zero) }
                LiquidGlassCircleActionButton(
                    onClick = { onMoreClick(moreButtonBounds) },
                    size = 38.dp,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        // 在按钮内部按压缩放 graphicsLayer 之前采集 38dp 视觉圆球的根坐标，确保菜单精准对齐
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                moreButtonBounds = coords.boundsInRoot()
                            }
                        },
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

/**
 * 单个文件/目录条目「⋯」按钮的锚点液态玻璃悬浮操作菜单（经由 Layer 3 [LiquidAnchoredMenuOverlay] 弹出）：
 * - 按原有条件保留全部操作：导入、导出、重命名与危险红删除；
 * - 缓存退场快照保障 150ms 淡出平滑，并在触发后续弹窗（重命名/删除确认）前先关闭悬浮菜单避免 Layer 3 叠层。
 */
@Composable
private fun FileItemMenuOverlay(
    file: File?,
    currentInBaseDir: Boolean,
    configurationEditable: Boolean,
    anchorBounds: Rect?,
    onDismiss: () -> Unit,
    onImportFile: (File) -> Unit,
    onExportFile: (File) -> Unit,
    onRenameFile: (File) -> Unit,
    onDeleteFile: (File) -> Unit,
) {
    // 缓存最后一次非空文件与目录上下文，确保关闭时的 150ms 退场淡出动画内容不突然消失
    var lastRenderedFile by remember { mutableStateOf<File?>(null) }
    var lastRenderedInBaseDir by remember { mutableStateOf(currentInBaseDir) }
    var lastRenderedEditable by remember { mutableStateOf(configurationEditable) }
    if (file != null) {
        lastRenderedFile = file
        lastRenderedInBaseDir = currentInBaseDir
        lastRenderedEditable = configurationEditable
    }

    LiquidAnchoredMenuOverlay(
        expanded = file != null,
        anchorBounds = anchorBounds,
        onDismiss = onDismiss,
    ) { dismiss ->
        val target = file ?: lastRenderedFile ?: return@LiquidAnchoredMenuOverlay
        val inBaseDir = if (file != null) currentInBaseDir else lastRenderedInBaseDir
        val editable = if (file != null) configurationEditable else lastRenderedEditable
        val sizeSubtitle = remember(target.isDirectory, target.size) {
            if (target.isDirectory) null else target.size.toBytesString()
        }

        val canImport = !target.isDirectory && (!inBaseDir || editable)
        val canExport = !target.isDirectory && target.size > 0L
        val canRename = !inBaseDir
        val canDelete = !inBaseDir
        val hasNormalActions = canImport || canExport || canRename

        LiquidAnchoredMenuHeader(
            title = target.name,
            subtitle = sizeSubtitle,
        )
        LiquidAnchoredMenuDivider()

        if (canImport) {
            LiquidAnchoredMenuItem(
                text = stringResource(R.string.import_),
                leadingIcon = { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_get_app),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    onImportFile(target)
                },
            )
        }

        if (canExport) {
            LiquidAnchoredMenuItem(
                text = stringResource(R.string.export),
                leadingIcon = { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_publish),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    onExportFile(target)
                },
            )
        }

        if (canRename) {
            LiquidAnchoredMenuItem(
                text = stringResource(R.string.rename),
                leadingIcon = { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_edit),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    onRenameFile(target)
                },
            )
        }

        if (canDelete) {
            if (hasNormalActions) {
                LiquidAnchoredMenuDivider()
            }
            LiquidAnchoredMenuItem(
                text = stringResource(R.string.delete),
                danger = true,
                leadingIcon = { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_outline_delete),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    onDeleteFile(target)
                },
            )
        }
    }
}
