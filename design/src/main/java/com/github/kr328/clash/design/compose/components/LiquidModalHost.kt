package com.github.kr328.clash.design.compose.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * 液态玻璃警告对话框交互结果。
 */
enum class LiquidAlertResult {
    Confirmed,
    Dismissed,
    Neutral,
    Cancelled,
}

/**
 * 液态玻璃文本输入对话框交互结果（显式区分确认输入、重置为空/默认、取消操作）。
 */
sealed interface LiquidTextInputResult {
    @Immutable
    data class Confirmed(val value: String) : LiquidTextInputResult
    data object Reset : LiquidTextInputResult
    data object Dismissed : LiquidTextInputResult
}

/**
 * 液态玻璃进度对话框实时状态。
 */
@Immutable
data class LiquidProgressState(
    val title: String = "",
    val message: String = "",
    /** `null` 表示不确定进度条；`0f..1f` 表示确定进度 */
    val progress: Float? = null,
    val cancellable: Boolean = false,
    val cancelLabel: String? = null,
)

/**
 * 树内液态玻璃模态浮层请求（直接挂载在根容器 Layer 3，避免独立 Window 无法采样页面 Backdrop 的缺陷）。
 */
sealed interface LiquidModalRequest {
    val id: Long
    val dismissOnBackPress: Boolean
    val dismissOnClickOutside: Boolean

    data class Alert(
        override val id: Long,
        val title: String,
        val message: String,
        val confirmLabel: String,
        val dismissLabel: String? = null,
        val neutralLabel: String? = null,
        override val dismissOnBackPress: Boolean = true,
        override val dismissOnClickOutside: Boolean = true,
        val onResult: (LiquidAlertResult) -> Unit,
    ) : LiquidModalRequest

    data class TextInput(
        override val id: Long,
        val title: String,
        val initialValue: String = "",
        val label: String? = null,
        val placeholder: String? = null,
        val hint: String? = null,
        val singleLine: Boolean = true,
        val confirmLabel: String,
        val dismissLabel: String,
        val resetLabel: String? = null,
        val validator: (String) -> String? = { null },
        override val dismissOnBackPress: Boolean = true,
        override val dismissOnClickOutside: Boolean = true,
        val onResult: (LiquidTextInputResult) -> Unit,
    ) : LiquidModalRequest

    data class Progress(
        override val id: Long,
        val stateFlow: StateFlow<LiquidProgressState>,
        override val dismissOnBackPress: Boolean = false,
        override val dismissOnClickOutside: Boolean = false,
        val onCancel: (() -> Unit)? = null,
    ) : LiquidModalRequest

    data class BottomSheet(
        override val id: Long,
        val title: String? = null,
        val subtitle: String? = null,
        override val dismissOnBackPress: Boolean = true,
        override val dismissOnClickOutside: Boolean = true,
        val onDismissed: () -> Unit = {},
        val content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
    ) : LiquidModalRequest

    data class Custom(
        override val id: Long,
        override val dismissOnBackPress: Boolean = true,
        override val dismissOnClickOutside: Boolean = true,
        val onDismissed: () -> Unit = {},
        val content: @Composable (backdrop: Backdrop, dismiss: () -> Unit) -> Unit,
    ) : LiquidModalRequest
}

/**
 * 全局树内液态玻璃模态宿主状态控制器：
 * 同时支持挂起式业务调用（如 `showAlert`、`requestTextInput`、`withProgress`）与声明式 `BottomSheet`/`Custom` 弹窗。
 */
@Stable
class LiquidModalHostState {
    private val idGenerator = AtomicLong(1L)
    private val modalStack = mutableStateListOf<LiquidModalRequest>()

    val currentModal: LiquidModalRequest?
        get() = modalStack.lastOrNull()

    val modals: List<LiquidModalRequest>
        get() = modalStack

    val modalCount: Int
        get() = modalStack.size

    private fun removeById(id: Long) {
        val index = modalStack.indexOfLast { it.id == id }
        if (index >= 0) {
            modalStack.removeAt(index)
        }
    }

    suspend fun showAlert(
        title: String,
        message: String,
        confirmLabel: String,
        dismissLabel: String? = null,
        neutralLabel: String? = null,
        cancellable: Boolean = true,
    ): LiquidAlertResult {
        val deferred = CompletableDeferred<LiquidAlertResult>()
        val id = idGenerator.getAndIncrement()
        modalStack.add(
            LiquidModalRequest.Alert(
                id = id,
                title = title,
                message = message,
                confirmLabel = confirmLabel,
                dismissLabel = dismissLabel,
                neutralLabel = neutralLabel,
                dismissOnBackPress = cancellable,
                dismissOnClickOutside = cancellable,
                onResult = { result ->
                    removeById(id)
                    deferred.complete(result)
                },
            )
        )
        return try {
            deferred.await()
        } finally {
            removeById(id)
            if (!deferred.isCompleted) {
                deferred.complete(LiquidAlertResult.Cancelled)
            }
        }
    }

    suspend fun requestTextInput(
        title: String,
        confirmLabel: String,
        dismissLabel: String,
        initialValue: String = "",
        label: String? = null,
        placeholder: String? = null,
        hint: String? = null,
        resetLabel: String? = null,
        singleLine: Boolean = true,
        validator: (String) -> String? = { null },
    ): LiquidTextInputResult {
        val deferred = CompletableDeferred<LiquidTextInputResult>()
        val id = idGenerator.getAndIncrement()
        modalStack.add(
            LiquidModalRequest.TextInput(
                id = id,
                title = title,
                initialValue = initialValue,
                label = label,
                placeholder = placeholder,
                hint = hint,
                singleLine = singleLine,
                confirmLabel = confirmLabel,
                dismissLabel = dismissLabel,
                resetLabel = resetLabel,
                validator = validator,
                onResult = { value ->
                    removeById(id)
                    deferred.complete(value)
                },
            )
        )
        return try {
            deferred.await()
        } finally {
            removeById(id)
            if (!deferred.isCompleted) {
                deferred.complete(LiquidTextInputResult.Dismissed)
            }
        }
    }

    suspend fun <T> withProgress(
        initialState: LiquidProgressState,
        onCancel: (() -> Unit)? = null,
        block: suspend (update: (LiquidProgressState) -> Unit) -> T,
    ): T {
        val id = idGenerator.getAndIncrement()
        val flow = MutableStateFlow(initialState)
        modalStack.add(
            LiquidModalRequest.Progress(
                id = id,
                stateFlow = flow.asStateFlow(),
                dismissOnBackPress = initialState.cancellable,
                dismissOnClickOutside = false,
                onCancel = onCancel,
            )
        )
        return try {
            block { next -> flow.value = next }
        } finally {
            removeById(id)
        }
    }

    fun showBottomSheet(
        title: String? = null,
        subtitle: String? = null,
        cancellable: Boolean = true,
        onDismissed: () -> Unit = {},
        content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
    ) {
        val id = idGenerator.getAndIncrement()
        modalStack.add(
            LiquidModalRequest.BottomSheet(
                id = id,
                title = title,
                subtitle = subtitle,
                dismissOnBackPress = cancellable,
                dismissOnClickOutside = cancellable,
                onDismissed = {
                    removeById(id)
                    onDismissed()
                },
                content = content,
            )
        )
    }

    fun showCustom(
        cancellable: Boolean = true,
        onDismissed: () -> Unit = {},
        content: @Composable (backdrop: Backdrop, dismiss: () -> Unit) -> Unit,
    ): () -> Unit {
        val id = idGenerator.getAndIncrement()
        modalStack.add(
            LiquidModalRequest.Custom(
                id = id,
                dismissOnBackPress = cancellable,
                dismissOnClickOutside = cancellable,
                onDismissed = {
                    removeById(id)
                    onDismissed()
                },
                content = content,
            )
        )
        return {
            removeById(id)
        }
    }

    fun dismiss() {
        when (val active = modalStack.lastOrNull()) {
            is LiquidModalRequest.Alert -> active.onResult(LiquidAlertResult.Cancelled)
            is LiquidModalRequest.TextInput -> active.onResult(LiquidTextInputResult.Dismissed)
            is LiquidModalRequest.Progress -> {
                if (active.stateFlow.value.cancellable) {
                    removeById(active.id)
                    active.onCancel?.invoke()
                }
            }
            is LiquidModalRequest.BottomSheet -> active.onDismissed()
            is LiquidModalRequest.Custom -> active.onDismissed()
            null -> Unit
        }
    }
}

val LocalLiquidModalHostState: ProvidableCompositionLocal<LiquidModalHostState> =
    compositionLocalOf { LiquidModalHostState() }

@Composable
fun rememberLiquidModalHostState(): LiquidModalHostState = remember { LiquidModalHostState() }

/**
 * 树内液态玻璃模态弹窗宿主（Layer 3），直接采样 [LocalContentBackdrop] 实现全屏真实背景折射。
 */
@Composable
fun LiquidModalHost(
    hostState: LiquidModalHostState = LocalLiquidModalHostState.current,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalContentBackdrop.current,
) {
    val activeModal = hostState.currentModal
    val isNight = LocalIsNight.current
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    // 全应用零模糊高通透弹窗：加深背景遮罩并纳入采样源，既保留液态边缘折射又稳稳压住底层文字；
    // 暗黑模式用深黑压暗遮罩衬托浅色文字，浅色模式用高覆盖冷银遮罩淡化底层杂色并确保深色文字清晰可读
    val scrimColor = if (isNight) {
        Color(0xFF04070D).copy(alpha = 0.84f)
    } else {
        Color(0xFFDCE3EE).copy(alpha = 0.86f)
    }
    val scrimLayerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val modalBackdrop = if (scrimLayerBackdrop != null) {
        rememberCombinedBackdrop(backdrop, scrimLayerBackdrop)
    } else {
        backdrop
    }

    // 缓存最后一个非空弹窗实例，保证 AnimatedVisibility 退场淡出/缩放/下滑动画完整渲染
    var lastRenderedModal by remember { mutableStateOf<LiquidModalRequest?>(null) }
    if (activeModal != null) {
        lastRenderedModal = activeModal
    }

    // 实时订阅 Progress 弹窗的 cancellable 状态，避免冻结在初始值上
    val activeProgressCancellable = if (activeModal is LiquidModalRequest.Progress) {
        activeModal.stateFlow.collectAsState().value.cancellable
    } else {
        activeModal?.dismissOnBackPress == true
    }

    BackHandler(enabled = activeModal != null) {
        if (activeProgressCancellable) {
            hostState.dismiss()
        }
    }

    AnimatedVisibility(
        visible = activeModal != null,
        enter = fadeIn(animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(150)),
        modifier = modifier.fillMaxSize(),
    ) {
        val visibleModals = hostState.modals.ifEmpty {
            listOfNotNull(lastRenderedModal)
        }
        if (visibleModals.isEmpty()) return@AnimatedVisibility
        val topModal = visibleModals.last()
        val isInteractive = activeModal != null

        // 当退场动画完全结束、AnimatedVisibility 卸载子树时释放缓存引用，防止强引用泄漏
        DisposableEffect(Unit) {
            onDispose {
                if (hostState.currentModal == null) {
                    lastRenderedModal = null
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            // 底层独立遮罩兄弟节点：录制到 scrimLayerBackdrop，避免与弹窗自身产生自采样递归
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (scrimLayerBackdrop != null) {
                            Modifier.layerBackdrop(scrimLayerBackdrop)
                        } else {
                            Modifier
                        }
                    )
                    .background(scrimColor)
                    .clickable(
                        enabled = isInteractive,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (topModal.dismissOnClickOutside) {
                            hostState.dismiss()
                        }
                    },
            )

            visibleModals.forEachIndexed { index, modal ->
                val isTop = index == visibleModals.lastIndex
                val modalInteractive = isInteractive && isTop
                val alignment = if (modal is LiquidModalRequest.BottomSheet) {
                    Alignment.BottomCenter
                } else {
                    Alignment.Center
                }
                val panelModifier = if (modal is LiquidModalRequest.BottomSheet) {
                    Modifier.animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            initialOffsetY = { it / 2 },
                        ),
                        exit = slideOutVertically(
                            animationSpec = tween(160),
                            targetOffsetY = { it / 2 },
                        ),
                    )
                } else {
                    Modifier.animateEnterExit(
                        enter = scaleIn(
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
                            initialScale = 0.92f,
                        ),
                        exit = scaleOut(
                            animationSpec = tween(140),
                            targetScale = 0.94f,
                        ),
                    )
                }

                key(modal.id) {
                    // 堆叠第二层弹窗时在底层与顶层之间铺一层柔和隔断遮罩，既保活底层状态与协程又突出顶层焦点
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(scrimColor.copy(alpha = scrimColor.alpha * 0.65f))
                                .clickable(
                                    enabled = modalInteractive,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (modal.dismissOnClickOutside) {
                                        hostState.dismiss()
                                    }
                                }
                        )
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = alignment,
                    ) {
                        when (modal) {
                            is LiquidModalRequest.Alert -> {
                                LiquidAlertDialogSurface(
                                    title = modal.title,
                                    message = modal.message,
                                    confirmLabel = modal.confirmLabel,
                                    dismissLabel = modal.dismissLabel,
                                    neutralLabel = modal.neutralLabel,
                                    onConfirm = { if (modalInteractive) modal.onResult(LiquidAlertResult.Confirmed) },
                                    onDismiss = { if (modalInteractive) modal.onResult(LiquidAlertResult.Dismissed) },
                                    onNeutral = { if (modalInteractive) modal.onResult(LiquidAlertResult.Neutral) },
                                    modifier = panelModifier,
                                    backdrop = modalBackdrop,
                                )
                            }

                            is LiquidModalRequest.TextInput -> {
                                LiquidTextInputDialogSurface(
                                    title = modal.title,
                                    initialValue = modal.initialValue,
                                    label = modal.label,
                                    placeholder = modal.placeholder,
                                    hint = modal.hint,
                                    singleLine = modal.singleLine,
                                    confirmLabel = modal.confirmLabel,
                                    dismissLabel = modal.dismissLabel,
                                    resetLabel = modal.resetLabel,
                                    validator = modal.validator,
                                    onConfirm = { value ->
                                        if (modalInteractive) modal.onResult(LiquidTextInputResult.Confirmed(value))
                                    },
                                    onReset = {
                                        if (modalInteractive) modal.onResult(LiquidTextInputResult.Reset)
                                    },
                                    onDismiss = {
                                        if (modalInteractive) modal.onResult(LiquidTextInputResult.Dismissed)
                                    },
                                    modifier = panelModifier,
                                    backdrop = modalBackdrop,
                                )
                            }

                            is LiquidModalRequest.Progress -> {
                                val progressState by modal.stateFlow.collectAsState()
                                LiquidProgressDialogSurface(
                                    state = progressState,
                                    onCancel = modal.onCancel?.let { cancelAction ->
                                        {
                                            if (modalInteractive) {
                                                cancelAction()
                                            }
                                        }
                                    },
                                    modifier = panelModifier,
                                    backdrop = modalBackdrop,
                                )
                            }

                            is LiquidModalRequest.BottomSheet -> {
                                LiquidBottomSheetSurface(
                                    title = modal.title,
                                    subtitle = modal.subtitle,
                                    modifier = panelModifier,
                                    backdrop = modalBackdrop,
                                    content = {
                                        modal.content(this) {
                                            if (modalInteractive) modal.onDismissed()
                                        }
                                    },
                                )
                            }

                            is LiquidModalRequest.Custom -> {
                                Box(
                                    modifier = panelModifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    )
                                ) {
                                    modal.content(modalBackdrop) {
                                        if (modalInteractive) modal.onDismissed()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 声明式液态玻璃警告对话框面板（也可直接配合页面本地状态独立渲染）。
 */
@Composable
fun LiquidAlertDialogSurface(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
    neutralLabel: String? = null,
    onNeutral: (() -> Unit)? = null,
    backdrop: Backdrop = LocalContentBackdrop.current,
) {
    val colors = ClashLiquidTheme.colors
    Column(
        modifier = modifier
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
            text = title,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            ),
        )
        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = message,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!neutralLabel.isNullOrBlank() && onNeutral != null) {
                TextButton(onClick = onNeutral) {
                    Text(text = neutralLabel, color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.weight(1f))
            }
            if (!dismissLabel.isNullOrBlank() && onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text(text = dismissLabel, color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            LiquidCapsuleButton(
                text = confirmLabel,
                onClick = onConfirm,
                emphasized = true,
                backdrop = backdrop,
            )
        }
    }
}

/**
 * 声明式液态玻璃文本输入对话框面板（支持实时校验与重置按钮）。
 */
@Composable
fun LiquidTextInputDialogSurface(
    title: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialValue: String = "",
    label: String? = null,
    placeholder: String? = null,
    hint: String? = null,
    resetLabel: String? = null,
    onReset: (() -> Unit)? = null,
    singleLine: Boolean = true,
    validator: (String) -> String? = { null },
    backdrop: Backdrop = LocalContentBackdrop.current,
) {
    val colors = ClashLiquidTheme.colors
    var fieldValue by remember(initialValue) {
        mutableStateOf(
            TextFieldValue(
                text = initialValue,
                selection = TextRange(0, initialValue.length),
            )
        )
    }
    val focusRequester = remember { FocusRequester() }
    val errorText = remember(fieldValue.text, validator) { validator(fieldValue.text) }
    val isValid = errorText == null

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Column(
        modifier = modifier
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
            text = title,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            ),
        )
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = fieldValue,
            onValueChange = { fieldValue = it },
            singleLine = singleLine,
            isError = !isValid,
            label = label?.let { { Text(text = it) } },
            placeholder = placeholder?.let { { Text(text = it) } },
            supportingText = (errorText?.takeIf { it.isNotEmpty() } ?: hint)?.let { msg ->
                {
                    Text(
                        text = msg,
                        color = if (!isValid && !errorText.isNullOrEmpty()) colors.error else colors.textSecondary,
                    )
                }
            },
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
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!resetLabel.isNullOrBlank()) {
                TextButton(onClick = { onReset?.invoke() ?: onConfirm("") }) {
                    Text(text = resetLabel, color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(onClick = onDismiss) {
                Text(text = dismissLabel, color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.width(6.dp))
            LiquidCapsuleButton(
                text = confirmLabel,
                onClick = { if (isValid) onConfirm(fieldValue.text) },
                enabled = isValid,
                emphasized = true,
                backdrop = backdrop,
            )
        }
    }
}

/**
 * 声明式液态玻璃进度对话框面板（支持确定与不确定进度条）。
 */
@Composable
fun LiquidProgressDialogSurface(
    state: LiquidProgressState,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
    backdrop: Backdrop = LocalContentBackdrop.current,
) {
    val colors = ClashLiquidTheme.colors
    Column(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .widthIn(min = 280.dp, max = 400.dp)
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
        if (state.title.isNotBlank()) {
            Text(
                text = state.title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                ),
            )
        }
        if (state.message.isNotBlank()) {
            if (state.title.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
            }
            Text(
                text = state.message,
                color = if (state.title.isNotBlank()) colors.textSecondary else colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        val progressValue = state.progress
        if (progressValue == null) {
            LinearProgressIndicator(
                color = colors.primary,
                trackColor = colors.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(ContinuousRoundedCornerShape(50)),
            )
        } else {
            LinearProgressIndicator(
                progress = { progressValue.coerceIn(0f, 1f) },
                color = colors.primary,
                trackColor = colors.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(ContinuousRoundedCornerShape(50)),
            )
        }
        if (!state.cancelLabel.isNullOrBlank() && onCancel != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onCancel) {
                    Text(
                        text = state.cancelLabel,
                        color = colors.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

/**
 * 声明式液态玻璃底部抽屉面板（带顶部拖拽指示条与底部安全区留白）。
 */
@Composable
fun LiquidBottomSheetSurface(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    backdrop: Backdrop = LocalContentBackdrop.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val sheetShape = ContinuousRoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .clashLiquidGlass(
                shape = sheetShape,
                backdrop = backdrop,
                spec = LiquidGlassSpecs.Modal,
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        // 顶部液态抽屉指示短条
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(38.dp)
                .height(4.dp)
                .clip(ContinuousRoundedCornerShape(50))
                .background(colors.textSecondary.copy(alpha = 0.35f))
        )

        if (!title.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}
