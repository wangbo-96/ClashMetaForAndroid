package com.github.kr328.clash.design.compose.preference

import android.content.Context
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCircleActionButton
import com.github.kr328.clash.design.compose.components.LiquidGlassDivider
import com.github.kr328.clash.design.compose.components.LiquidGlassTextField
import com.github.kr328.clash.design.compose.components.LiquidGlassVerticalDivider
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidModalGlassPanel
import com.github.kr328.clash.design.compose.components.LiquidTextInputResult
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.dialog.showLiquidCustomModal
import com.github.kr328.clash.design.compose.dialog.withLiquidModalHost
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.preference.TextAdapter
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * 液态玻璃单选列表浮层（替代传统 `ListPopupWindow`），点击条目返回选中索引，取消返回 `null`。
 */
suspend fun Context.showLiquidSelectableListDialog(
    title: CharSequence,
    items: List<CharSequence>,
    selectedIndex: Int,
): Int? {
    return showLiquidCustomModal<Int?>(defaultResult = null, cancellable = true) { backdrop, finish ->
        val colors = ClashLiquidTheme.colors
        val modalShape = ContinuousRoundedCornerShape(28.dp)
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 420.dp)
                .fillMaxWidth()
                .clashLiquidGlass(
                    shape = modalShape,
                    backdrop = backdrop,
                    spec = LiquidGlassSpecs.Modal,
                )
                .clip(modalShape)
                .padding(vertical = 18.dp),
        ) {
            Text(
                text = title.toString(),
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
                modifier = Modifier.padding(horizontal = 22.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                itemsIndexed(items) { index, label ->
                    val isSelected = index == selectedIndex
                    val rowInteractionSource = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .liquidPressHighlight(rowInteractionSource)
                            .focusable(interactionSource = rowInteractionSource)
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                interactionSource = rowInteractionSource,
                                indication = null,
                                onClick = { finish(index) },
                            )
                            .padding(horizontal = 22.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label.toString(),
                            color = if (isSelected) colors.primary else colors.textPrimary,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (index < items.lastIndex) {
                        LiquidGlassDivider(horizontalPadding = 22.dp)
                    }
                }
            }
        }
    }
}

private enum class EditableListModalAction {
    Cancel,
    Apply,
    Reset,
}

private data class KeyedEditableEntry<T>(
    val id: Long,
    val value: T,
)

/**
 * 液态玻璃列表编辑器弹窗（替代 `FullScreenDialog` + `EditableTextListAdapter`）：
 * 支持顶部 `+` 新增、点击已有条目原地编辑、按稳定 `id` 安全删除，以及底部 `Reset` / `Cancel` / `OK` 操作。
 */
suspend fun <T> Context.requestLiquidEditableTextList(
    initialValue: List<T>?,
    adapter: TextAdapter<T>,
    title: CharSequence,
): List<T>? = coroutineScope {
    val editorScope = this
    val idGen = AtomicLong(1L)
    val itemsState = mutableStateListOf<KeyedEditableEntry<T>>().apply {
        initialValue?.forEach { add(KeyedEditableEntry(idGen.getAndIncrement(), it)) }
    }

    val action = showLiquidCustomModal(
        defaultResult = EditableListModalAction.Cancel,
        cancellable = true,
    ) { backdrop, finish ->
        LiquidEditableListOverlaySurface(
            title = title.toString(),
            itemCount = itemsState.size,
            backdrop = backdrop,
            onAddClick = {
                editorScope.launch {
                    val added = requestLiquidListEntryInput(
                        title = title,
                        initialValue = "",
                    )
                    if (added != null) {
                        itemsState.add(KeyedEditableEntry(idGen.getAndIncrement(), adapter.to(added)))
                    }
                }
            },
            onReset = { finish(EditableListModalAction.Reset) },
            onCancel = { finish(EditableListModalAction.Cancel) },
            onApply = { finish(EditableListModalAction.Apply) },
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = itemsState,
                    key = { entry -> entry.id },
                ) { entry ->
                    val entryId = entry.id
                    val display = remember(entry.value) { adapter.from(entry.value) }
                    EditableEntryRow(
                        primaryText = display,
                        secondaryText = null,
                        onClick = {
                            editorScope.launch {
                                val edited = requestLiquidListEntryInput(
                                    title = title,
                                    initialValue = display,
                                )
                                if (edited != null) {
                                    // 通过稳定 id 定位条目原地更新，避免并发或快速增删导致索引错位
                                    val targetIndex = itemsState.indexOfFirst { it.id == entryId }
                                    if (targetIndex >= 0) {
                                        itemsState[targetIndex] = itemsState[targetIndex].copy(
                                            value = adapter.to(edited)
                                        )
                                    }
                                }
                            }
                        },
                        onDelete = {
                            val targetIndex = itemsState.indexOfFirst { it.id == entryId }
                            if (targetIndex >= 0) {
                                itemsState.removeAt(targetIndex)
                            }
                        },
                    )
                }
            }
        }
    }

    when (action) {
        EditableListModalAction.Cancel -> initialValue
        EditableListModalAction.Apply -> itemsState.map { it.value }
        EditableListModalAction.Reset -> null
    }
}

/**
 * 单条列表项输入弹窗（支持新增与原地编辑，空输入不可确认，取消返回 `null`）。
 */
private suspend fun Context.requestLiquidListEntryInput(
    title: CharSequence,
    initialValue: String,
): String? {
    val okLabel = getString(R.string.ok)
    val cancelLabel = getString(R.string.cancel)
    val blankError = getString(R.string.should_not_be_blank)

    return withLiquidModalHost { hostState ->
        val result = hostState.requestTextInput(
            title = title.toString(),
            confirmLabel = okLabel,
            dismissLabel = cancelLabel,
            initialValue = initialValue,
            label = title.toString(),
            singleLine = true,
            validator = { candidate ->
                if (candidate.isNotBlank()) null else blankError
            },
        )
        when (result) {
            is LiquidTextInputResult.Confirmed -> result.value.trim().takeIf { it.isNotEmpty() }
            LiquidTextInputResult.Reset,
            LiquidTextInputResult.Dismissed -> null
        }
    }
}

/**
 * 液态玻璃键值对编辑器弹窗（替代 `FullScreenDialog` + `EditableTextMapAdapter`）：
 * 支持点击已有键值对原地编辑、按稳定 `id` 定位增删改，以及重复键显式警告确认替换而非静默覆盖。
 */
suspend fun <K, V> Context.requestLiquidEditableTextMap(
    initialValue: Map<K, V>?,
    keyAdapter: TextAdapter<K>,
    valueAdapter: TextAdapter<V>,
    title: CharSequence,
): Map<K, V>? = coroutineScope {
    val editorScope = this
    val idGen = AtomicLong(1L)
    val entriesState = mutableStateListOf<KeyedEditableEntry<Pair<K, V>>>().apply {
        initialValue?.forEach { (k, v) ->
            add(KeyedEditableEntry(idGen.getAndIncrement(), k to v))
        }
    }

    val action = showLiquidCustomModal(
        defaultResult = EditableListModalAction.Cancel,
        cancellable = true,
    ) { backdrop, finish ->
        LiquidEditableListOverlaySurface(
            title = title.toString(),
            itemCount = entriesState.size,
            backdrop = backdrop,
            onAddClick = {
                editorScope.launch {
                    val existingKeys = entriesState.map { keyAdapter.from(it.value.first) }.toSet()
                    val pair = requestLiquidMapEntryInput(
                        title = title,
                        existingKeys = existingKeys,
                    ) ?: return@launch

                    val newKeyText = pair.first
                    val newValueText = pair.second
                    val duplicateEntry = entriesState.firstOrNull {
                        keyAdapter.from(it.value.first) == newKeyText
                    }
                    if (duplicateEntry != null) {
                        if (!confirmDuplicateMapKeyReplace(newKeyText)) return@launch
                        val duplicateIdx = entriesState.indexOfFirst { it.id == duplicateEntry.id }
                        if (duplicateIdx >= 0) {
                            entriesState[duplicateIdx] = entriesState[duplicateIdx].copy(
                                value = keyAdapter.to(newKeyText) to valueAdapter.to(newValueText),
                            )
                        }
                    } else {
                        entriesState.add(
                            KeyedEditableEntry(
                                idGen.getAndIncrement(),
                                keyAdapter.to(newKeyText) to valueAdapter.to(newValueText),
                            )
                        )
                    }
                }
            },
            onReset = { finish(EditableListModalAction.Reset) },
            onCancel = { finish(EditableListModalAction.Cancel) },
            onApply = { finish(EditableListModalAction.Apply) },
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = entriesState,
                    key = { entry -> entry.id },
                ) { entry ->
                    val entryId = entry.id
                    val (k, v) = entry.value
                    val keyText = remember(k) { keyAdapter.from(k) }
                    val valueText = remember(v) { valueAdapter.from(v) }
                    EditableEntryRow(
                        primaryText = keyText,
                        secondaryText = valueText,
                        onClick = {
                            editorScope.launch {
                                val otherKeys = entriesState
                                    .filter { it.id != entryId }
                                    .map { keyAdapter.from(it.value.first) }
                                    .toSet()
                                val pair = requestLiquidMapEntryInput(
                                    title = title,
                                    initialKey = keyText,
                                    initialValue = valueText,
                                    existingKeys = otherKeys,
                                ) ?: return@launch

                                val newKeyText = pair.first
                                val newValueText = pair.second
                                val duplicateEntry = entriesState.firstOrNull {
                                    it.id != entryId && keyAdapter.from(it.value.first) == newKeyText
                                }
                                if (duplicateEntry != null) {
                                    if (!confirmDuplicateMapKeyReplace(newKeyText)) return@launch
                                    // 显式确认替换已有同键条目，同时移除旧条目，避免列表出现重复键
                                    val duplicateIdx = entriesState.indexOfFirst { it.id == duplicateEntry.id }
                                    if (duplicateIdx >= 0) {
                                        entriesState[duplicateIdx] = entriesState[duplicateIdx].copy(
                                            value = keyAdapter.to(newKeyText) to valueAdapter.to(newValueText),
                                        )
                                    }
                                    val selfIdx = entriesState.indexOfFirst { it.id == entryId }
                                    if (selfIdx >= 0) {
                                        entriesState.removeAt(selfIdx)
                                    }
                                } else {
                                    val selfIdx = entriesState.indexOfFirst { it.id == entryId }
                                    if (selfIdx >= 0) {
                                        entriesState[selfIdx] = entriesState[selfIdx].copy(
                                            value = keyAdapter.to(newKeyText) to valueAdapter.to(newValueText),
                                        )
                                    }
                                }
                            }
                        },
                        onDelete = {
                            val targetIndex = entriesState.indexOfFirst { it.id == entryId }
                            if (targetIndex >= 0) {
                                entriesState.removeAt(targetIndex)
                            }
                        },
                    )
                }
            }
        }
    }

    when (action) {
        EditableListModalAction.Cancel -> initialValue
        EditableListModalAction.Apply -> entriesState.associate { it.value }
        EditableListModalAction.Reset -> null
    }
}

/**
 * 重复键名替换二次确认弹窗，避免用户无感知地覆盖已有配置。
 */
private suspend fun Context.confirmDuplicateMapKeyReplace(key: String): Boolean {
    return showLiquidAlertDialog(
        title = getString(R.string.editor_duplicate_key_title),
        message = getString(R.string.editor_duplicate_key_message, key),
        positiveText = getString(R.string.editor_replace),
        negativeText = getString(R.string.cancel),
        cancelable = true,
    ) == AlertDialogAction.Positive
}

/**
 * 键值对新增/编辑输入弹窗：
 * - 支持预填 [initialKey] / [initialValue] 进行原地编辑；
 * - 实时检测键名是否与 [existingKeys] 重复并给出琥珀色警告文案；
 * - 当 Key 或 Value 为空时自动禁用确认按钮，任何取消路径均稳定返回 `null`。
 */
suspend fun Context.requestLiquidMapEntryInput(
    title: CharSequence,
    initialKey: String = "",
    initialValue: String = "",
    existingKeys: Set<String> = emptySet(),
): Pair<String, String>? {
    return showLiquidCustomModal<Pair<String, String>?>(defaultResult = null, cancellable = true) { backdrop, finish ->
        val colors = ClashLiquidTheme.colors
        var keyText by remember(initialKey) { mutableStateOf(initialKey) }
        var valueText by remember(initialValue) { mutableStateOf(initialValue) }
        val focusRequester = remember { FocusRequester() }
        val trimmedKey = keyText.trim()
        val trimmedValue = valueText.trim()
        val isDuplicateKey = trimmedKey.isNotEmpty() && trimmedKey in existingKeys
        val canConfirm = trimmedKey.isNotEmpty() && trimmedValue.isNotEmpty()

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }

        LiquidModalGlassPanel(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .widthIn(min = 280.dp, max = 420.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = ContinuousRoundedCornerShape(28.dp),
            backdrop = backdrop,
            spec = LiquidGlassSpecs.Modal,
            contentModifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
        ) { surfaceBackdrop ->
            Text(
                text = title.toString(),
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
            Spacer(modifier = Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                LiquidGlassTextField(
                    value = keyText,
                    onValueChange = { keyText = it },
                    label = stringResource(R.string.key),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
                if (isDuplicateKey) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.editor_duplicate_key_warning),
                        color = colors.delayMedium,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp,
                        ),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LiquidGlassTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = stringResource(R.string.value),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidCapsuleButton(
                    text = stringResource(R.string.cancel),
                    onClick = { finish(null) },
                    emphasized = false,
                    backdrop = surfaceBackdrop,
                )
                Spacer(modifier = Modifier.width(8.dp))
                LiquidCapsuleButton(
                    text = stringResource(if (isDuplicateKey) R.string.editor_replace else R.string.ok),
                    onClick = {
                        if (trimmedKey.isNotEmpty() && trimmedValue.isNotEmpty()) {
                            finish(trimmedKey to trimmedValue)
                        }
                    },
                    enabled = canConfirm,
                    emphasized = true,
                    backdrop = surfaceBackdrop,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiquidEditableListOverlaySurface(
    title: String,
    itemCount: Int,
    backdrop: Backdrop,
    onAddClick: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    listContent: @Composable () -> Unit,
) {
    val colors = ClashLiquidTheme.colors

    LiquidModalGlassPanel(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .widthIn(min = 300.dp, max = 460.dp)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        shape = ContinuousRoundedCornerShape(28.dp),
        backdrop = backdrop,
        spec = LiquidGlassSpecs.Modal,
        contentModifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
    ) { surfaceBackdrop ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            LiquidIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = stringResource(R.string._new),
                onClick = onAddClick,
                size = 38.dp,
                iconSize = 20.dp,
                tint = colors.primary,
                backdrop = surfaceBackdrop,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (itemCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.empty_list),
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                listContent()
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 使用 FlowRow 承载底部 3 按钮，窄屏或大字号下自动折行避免按钮裁切
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.reset),
                onClick = onReset,
                emphasized = false,
                backdrop = surfaceBackdrop,
            )
            LiquidCapsuleButton(
                text = stringResource(R.string.cancel),
                onClick = onCancel,
                emphasized = false,
                backdrop = surfaceBackdrop,
            )
            LiquidCapsuleButton(
                text = stringResource(R.string.ok),
                onClick = onApply,
                emphasized = true,
                backdrop = surfaceBackdrop,
            )
        }
    }
}

@Composable
private fun EditableEntryRow(
    primaryText: String,
    secondaryText: String?,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val cardShape = ContinuousRoundedCornerShape(14.dp)
    val editHighlightShape = ContinuousRoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
    val interactionSource = remember { MutableInteractionSource() }

    LightweightGlassCard(
        shape = cardShape,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧主体区域支持点击直接原地修改，与右侧删除按钮以发丝竖线清晰分隔防误触
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(editHighlightShape)
                    .liquidPressHighlight(
                        interactionSource = interactionSource,
                        shape = editHighlightShape,
                    )
                    .focusable(interactionSource = interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = primaryText,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!secondaryText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = secondaryText,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.edit),
                    tint = colors.textSecondary.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp),
                )
            }

            LiquidGlassVerticalDivider(height = 24.dp)

            Box(
                modifier = Modifier.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassCircleActionButton(
                    onClick = onDelete,
                    size = 36.dp,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.delete),
                        tint = colors.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
