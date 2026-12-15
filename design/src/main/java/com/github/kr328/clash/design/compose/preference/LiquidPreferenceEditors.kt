package com.github.kr328.clash.design.compose.preference

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.dialog.showLiquidCustomModal
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.dialog.requestModelTextInput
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
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 420.dp)
                .fillMaxWidth()
                .clashLiquidGlass(
                    shape = ContinuousRoundedCornerShape(28.dp),
                    backdrop = backdrop,
                    spec = LiquidGlassSpecs.Modal,
                )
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .focusable()
                            .clickable(role = Role.RadioButton) { finish(index) }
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
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = colors.cardBorder.copy(alpha = 0.45f),
                            modifier = Modifier.padding(horizontal = 22.dp),
                        )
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
 * 支持顶部 `+` 叠加输入新条目、单条删除、以及底部 `Reset`（置空）/ `Cancel` / `OK` 操作。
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
                    val text = requestModelTextInput(
                        initial = "",
                        title = title,
                        hint = title,
                    )
                    if (text.isNotBlank()) {
                        itemsState.add(KeyedEditableEntry(idGen.getAndIncrement(), adapter.to(text)))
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
                    .heightIn(min = 120.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = itemsState,
                    key = { _, entry -> entry.id },
                ) { index, entry ->
                    val display = remember(entry.value) { adapter.from(entry.value) }
                    EditableEntryRow(
                        primaryText = display,
                        secondaryText = null,
                        onDelete = {
                            if (index in itemsState.indices) {
                                itemsState.removeAt(index)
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
 * 液态玻璃键值对编辑器弹窗（替代 `FullScreenDialog` + `EditableTextMapAdapter`），
 * 并修复旧版空键值点击 OK 导致挂起协程泄漏的缺陷。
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
                    val pair = requestLiquidMapEntryInput(title)
                    if (pair != null) {
                        entriesState.add(
                            KeyedEditableEntry(
                                idGen.getAndIncrement(),
                                keyAdapter.to(pair.first) to valueAdapter.to(pair.second),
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
                    .heightIn(min = 120.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = entriesState,
                    key = { _, entry -> entry.id },
                ) { index, entry ->
                    val (k, v) = entry.value
                    val keyText = remember(k) { keyAdapter.from(k) }
                    val valueText = remember(v) { valueAdapter.from(v) }
                    EditableEntryRow(
                        primaryText = keyText,
                        secondaryText = valueText,
                        onDelete = {
                            if (index in entriesState.indices) {
                                entriesState.removeAt(index)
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
 * 键值对新增输入弹窗（当 Key 或 Value 为空时自动禁用确认按钮，且任何取消路径均稳定恢复 `null`）。
 */
suspend fun Context.requestLiquidMapEntryInput(
    title: CharSequence,
): Pair<String, String>? {
    return showLiquidCustomModal<Pair<String, String>?>(defaultResult = null, cancellable = true) { backdrop, finish ->
        val colors = ClashLiquidTheme.colors
        var keyText by remember { mutableStateOf("") }
        var valueText by remember { mutableStateOf("") }
        val focusRequester = remember { FocusRequester() }
        val canConfirm = keyText.trim().isNotEmpty() && valueText.trim().isNotEmpty()

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }

        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 420.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .clashLiquidGlass(
                    shape = ContinuousRoundedCornerShape(28.dp),
                    backdrop = backdrop,
                    spec = LiquidGlassSpecs.Modal,
                )
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            Text(
                text = title.toString(),
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = keyText,
                onValueChange = { keyText = it },
                singleLine = true,
                label = { Text(text = stringResource(R.string.key)) },
                shape = ContinuousRoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.primary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it },
                singleLine = true,
                label = { Text(text = stringResource(R.string.value)) },
                shape = ContinuousRoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { finish(null) }) {
                    Text(text = stringResource(R.string.cancel), color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.width(6.dp))
                LiquidCapsuleButton(
                    text = stringResource(R.string.ok),
                    onClick = {
                        val k = keyText.trim()
                        val v = valueText.trim()
                        if (k.isNotEmpty() && v.isNotEmpty()) {
                            finish(k to v)
                        }
                    },
                    enabled = canConfirm,
                    emphasized = true,
                    backdrop = backdrop,
                )
            }
        }
    }
}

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

    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .widthIn(min = 300.dp, max = 460.dp)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .clashLiquidGlass(
                shape = ContinuousRoundedCornerShape(28.dp),
                backdrop = backdrop,
                spec = LiquidGlassSpecs.Modal,
            )
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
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
                backdrop = backdrop,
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
                    text = stringResource(R.string.empty),
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            listContent()
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onReset) {
                Text(text = stringResource(R.string.reset), color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onCancel) {
                Text(text = stringResource(R.string.cancel), color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.width(6.dp))
            LiquidCapsuleButton(
                text = stringResource(R.string.ok),
                onClick = onApply,
                emphasized = true,
                backdrop = backdrop,
            )
        }
    }
}

@Composable
private fun EditableEntryRow(
    primaryText: String,
    secondaryText: String?,
    onDelete: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(14.dp),
        contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
            LiquidIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.delete),
                onClick = onDelete,
                size = 36.dp,
                iconSize = 18.dp,
                tint = colors.error,
                useGlassBackground = false,
            )
        }
    }
}
