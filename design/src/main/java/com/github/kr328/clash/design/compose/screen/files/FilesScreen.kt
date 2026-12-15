package com.github.kr328.clash.design.compose.screen.files

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.SquircleShape
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.model.File
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.toBytesString

private data class FileSheetAction(
    @DrawableRes val iconRes: Int,
    @StringRes val labelRes: Int,
    val danger: Boolean,
    val onClick: () -> Unit,
)

/**
 * 可复用的 Compose “配置文件浏览” 页面入口（供 [com.github.kr328.clash.design.FilesDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 顶栏 `+` 按钮仅在子目录（`!currentInBaseDir`）时显示；
 * - 列表项严格采用 [LightweightGlassCard] 与稳定 `key = { it.id }` 保护 120Hz 滚动性能；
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
) {
    val colors = ClashLiquidTheme.colors
    val modalHostState = LocalLiquidModalHostState.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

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
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = ClashLiquidTheme.colors.cardBorder.copy(alpha = 0.45f),
                            modifier = Modifier.padding(start = 52.dp, end = 6.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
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
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.empty),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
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
                    )
                }
            }
        }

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
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        )
    }
}

@Composable
private fun FileRowCard(
    file: File,
    currentTimeMs: Long,
    showMenuButton: Boolean,
    onOpenClick: () -> Unit,
    onMoreClick: () -> Unit,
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

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(18.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth(),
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
                    .focusable()
                    .clickable(role = Role.Button, onClick = onOpenClick)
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
                Box(
                    modifier = Modifier
                        .width(0.75.dp)
                        .height(26.dp)
                        .background(colors.cardBorder.copy(alpha = 0.65f)),
                )

                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .focusable()
                        .clickable(role = Role.Button, onClick = onMoreClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.more),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .clip(ContinuousRoundedCornerShape(14.dp))
            .focusable()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (action.danger) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(SquircleShape())
                    .background(colors.error.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(action.iconRes),
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(19.dp),
                )
            }
        } else {
            LiquidIconBadge(
                painter = painterResource(action.iconRes),
                size = 34.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
        }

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
