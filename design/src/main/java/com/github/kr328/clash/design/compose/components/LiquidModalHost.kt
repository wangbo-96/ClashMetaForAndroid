package com.github.kr328.clash.design.compose.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpec
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
        val maxLines: Int = if (singleLine) 1 else 4,
        val keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
        val showPasteButton: Boolean = false,
        val delayErrorUntilInteracted: Boolean = true,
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
        maxLines: Int = if (singleLine) 1 else 4,
        keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
        showPasteButton: Boolean = false,
        delayErrorUntilInteracted: Boolean = true,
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
                maxLines = maxLines,
                keyboardOptions = keyboardOptions,
                showPasteButton = showPasteButton,
                delayErrorUntilInteracted = delayErrorUntilInteracted,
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
    // 柔和半透明背景遮罩：既让底层页面元素在模态面板边缘产生清晰可见的光学折射，又保证弹窗内文案稳定易读
    val scrimColor = if (isNight) {
        Color(0xFF04070D).copy(alpha = 0.56f)
    } else {
        Color(0xFFDCE3EE).copy(alpha = 0.50f)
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

    // 仅在存在活动弹窗时按 modal.id 动态挂载 BackHandler，确保其始终注册在 OnBackPressedDispatcher 栈顶，
    // 不会被晚于宿主挂载的页面 BackHandler 或 PredictiveBackHandler 抢先拦截返回事件。
    if (activeModal != null) {
        key(activeModal.id) {
            BackHandler(enabled = true) {
                if (activeProgressCancellable) {
                    hostState.dismiss()
                }
            }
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
            modifier = Modifier.fillMaxSize(),
        ) {
            // 逐层串联 Backdrop 采样链：每层仅采样位于自身之下的页面、下层弹窗及对应遮罩，杜绝自采样递归
            var accumulatedBackdrop: Backdrop = backdrop

            visibleModals.forEachIndexed { index, modal ->
                val isTop = index == visibleModals.lastIndex
                val hasUpperModal = !isTop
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

                val layerScrimColor = if (index == 0) {
                    scrimColor
                } else {
                    scrimColor.copy(alpha = scrimColor.alpha * 0.65f)
                }

                key(modal.id) {
                    val layerScrimBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
                    val lowerModalBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null

                    // 1. 当前层遮罩（独立兄弟节点录制到 layerScrimBackdrop，确保当前弹窗采样遮罩但无自采样）
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (layerScrimBackdrop != null) {
                                    Modifier.layerBackdrop(layerScrimBackdrop)
                                } else {
                                    Modifier
                                }
                            )
                            .background(layerScrimColor)
                            .clearAndSetSemantics {}
                            .clickable(
                                enabled = modalInteractive,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (topModal.dismissOnClickOutside) {
                                    hostState.dismiss()
                                }
                            },
                    )

                    val currentModalBackdrop: Backdrop = if (layerScrimBackdrop != null) {
                        rememberCombinedBackdrop(accumulatedBackdrop, layerScrimBackdrop)
                    } else {
                        accumulatedBackdrop
                    }

                    // 2. 当前层弹窗本体：仅当存在上层堆叠弹窗时录制到 lowerModalBackdrop，供上层弹窗真实折射下层弹窗
                    val modalInsetsModifier = if (modal is LiquidModalRequest.BottomSheet || modal is LiquidModalRequest.Custom) {
                        Modifier.imePadding()
                    } else {
                        Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .systemBarsPadding()
                            .imePadding()
                    }
                    val modalPaneTitle = if (modal is LiquidModalRequest.BottomSheet) {
                        stringResource(R.string.modal_sheet_pane)
                    } else {
                        stringResource(R.string.modal_dialog_pane)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (hasUpperModal && lowerModalBackdrop != null) {
                                    Modifier.layerBackdrop(lowerModalBackdrop)
                                } else {
                                    Modifier
                                }
                            )
                            .then(modalInsetsModifier)
                            .semantics {
                                isTraversalGroup = true
                                paneTitle = modalPaneTitle
                            },
                        contentAlignment = alignment,
                    ) {
                        CompositionLocalProvider(LocalContentBackdrop provides currentModalBackdrop) {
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
                                        backdrop = currentModalBackdrop,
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
                                        maxLines = modal.maxLines,
                                        keyboardOptions = modal.keyboardOptions,
                                        showPasteButton = modal.showPasteButton,
                                        delayErrorUntilInteracted = modal.delayErrorUntilInteracted,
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
                                        backdrop = currentModalBackdrop,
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
                                        backdrop = currentModalBackdrop,
                                    )
                                }

                                is LiquidModalRequest.BottomSheet -> {
                                    LiquidBottomSheetSurface(
                                        title = modal.title,
                                        subtitle = modal.subtitle,
                                        modifier = panelModifier,
                                        backdrop = currentModalBackdrop,
                                        onDismiss = if (modal.dismissOnClickOutside && modalInteractive) {
                                            { modal.onDismissed() }
                                        } else {
                                            null
                                        },
                                        content = {
                                            modal.content(this) {
                                                if (modalInteractive) modal.onDismissed()
                                            }
                                        },
                                    )
                                }

                                is LiquidModalRequest.Custom -> {
                                    Box(
                                        modifier = panelModifier.pointerInput(Unit) {
                                            detectTapGestures {}
                                        }
                                    ) {
                                        modal.content(currentModalBackdrop) {
                                            if (modalInteractive) modal.onDismissed()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. 若后面仍有更高层弹窗，将本层弹窗录制结果并入链式 Backdrop，供下一层继续折射采样
                    accumulatedBackdrop = if (hasUpperModal && lowerModalBackdrop != null) {
                        rememberCombinedBackdrop(currentModalBackdrop, lowerModalBackdrop)
                    } else {
                        currentModalBackdrop
                    }
                }
            }
        }
    }
}

/**
 * 液态玻璃弹窗面板容器：
 * - 在启用实时折射（Android 13+ `FullRefraction`）时，将弹窗玻璃底面与前景内容拆为同级双层，
 *   底面先完成 AGSL 光学折射并导出到独立的 `modalSurfaceBackdrop`，再经由 [LocalContentBackdrop]
 *   供弹窗内部按钮采样；
 * - 内部按钮折射的是“已叠加弹窗半透明底衬后的真实弹窗玻璃面”，彻底避免直接采样外层页面造成的“抠洞”，
 *   且双层共享同一容器并在同一帧按先后顺序绘制，首帧与缩放/拖拽动画期间均零滞后、零漂移；
 * - 在 `Lightweight` / `Off` 档位下跳过离屏录制，直接走单层渲染以保持零额外开销。
 */
@Composable
fun LiquidModalGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = ContinuousRoundedCornerShape(28.dp),
    backdrop: Backdrop = LocalContentBackdrop.current,
    spec: LiquidGlassSpec = LiquidGlassSpecs.Modal,
    contentModifier: Modifier = Modifier,
    content: @Composable ColumnScope.(surfaceBackdrop: Backdrop) -> Unit,
) {
    val context = LocalContext.current
    val resolvedTier = LocalGlassRenderTier.current.resolve(context)
    val usesRealtimeBackdrop = resolvedTier.usesRealtimeBackdrop && backdrop !== emptyBackdrop()

    if (!usesRealtimeBackdrop) {
        Column(
            modifier = modifier
                .clashLiquidGlass(
                    shape = shape,
                    backdrop = backdrop,
                    spec = spec,
                )
                .then(contentModifier),
        ) {
            content(backdrop)
        }
        return
    }

    val modalSurfaceBackdrop = rememberLayerBackdrop()

    // 外层 Box 宽高由前景 Column 决定，底层玻璃面通过 matchParentSize 严格贴合外框，
    // 并在前景内容之前完成绘制与 exportedBackdrop 录制，确保弹窗内按钮同帧采样实时折射。
    Box(
        modifier = modifier,
        propagateMinConstraints = true,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clashLiquidGlass(
                    shape = shape,
                    backdrop = backdrop,
                    spec = spec,
                    exportedBackdrop = modalSurfaceBackdrop,
                ),
        )

        Column(
            modifier = Modifier
                .clip(shape)
                .then(contentModifier),
        ) {
            CompositionLocalProvider(LocalContentBackdrop provides modalSurfaceBackdrop) {
                content(modalSurfaceBackdrop)
            }
        }
    }
}

/**
 * 声明式液态玻璃警告对话框面板（也可直接配合页面本地状态独立渲染）。
 */
@OptIn(ExperimentalLayoutApi::class)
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
    LiquidModalGlassPanel(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .widthIn(min = 280.dp, max = 420.dp)
            .fillMaxWidth()
            // 仅拦截点击不穿透到背景遮罩，不向 TalkBack 误报整块面板“可点击”
            .pointerInput(Unit) { detectTapGestures {} },
        shape = ContinuousRoundedCornerShape(28.dp),
        backdrop = backdrop,
        spec = LiquidGlassSpecs.Modal,
        contentModifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
    ) { surfaceBackdrop ->
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
        }
        if (message.isNotBlank()) {
            if (title.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
            }
            // 正文独立可滚动，确保长更新日志或报错堆栈不会把底部操作按钮顶出屏幕
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = message,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        // 使用 FlowRow 承载 1-3 个操作按钮：宽屏单行排开，窄屏或大字号自动换行不截断
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!neutralLabel.isNullOrBlank() && onNeutral != null) {
                LiquidCapsuleButton(
                    text = neutralLabel,
                    onClick = onNeutral,
                    emphasized = false,
                    backdrop = surfaceBackdrop,
                )
            }
            if (!dismissLabel.isNullOrBlank() && onDismiss != null) {
                LiquidCapsuleButton(
                    text = dismissLabel,
                    onClick = onDismiss,
                    emphasized = false,
                    backdrop = surfaceBackdrop,
                )
            }
            LiquidCapsuleButton(
                text = confirmLabel,
                onClick = onConfirm,
                emphasized = true,
                backdrop = surfaceBackdrop,
            )
        }
    }
}

/**
 * 声明式液态玻璃文本输入对话框面板（支持延迟错误高亮、键盘类型、IME 完成提交、一键粘贴与重置按钮）。
 */
@OptIn(ExperimentalLayoutApi::class)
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
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    showPasteButton: Boolean = false,
    delayErrorUntilInteracted: Boolean = true,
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
    // 初始为空的输入框未交互前不直接标红，避免用户刚打开弹窗就被整框红边干扰
    var hasInteracted by remember(initialValue) { mutableStateOf(initialValue.isNotEmpty()) }
    var attemptedSubmit by remember(initialValue) { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val errorText = remember(fieldValue.text, validator) { validator(fieldValue.text) }
    val isValid = errorText == null
    val showError = !isValid && (!delayErrorUntilInteracted || hasInteracted || attemptedSubmit)

    val resolvedKeyboardOptions = remember(keyboardOptions, singleLine) {
        if (keyboardOptions.imeAction == ImeAction.Unspecified && singleLine) {
            keyboardOptions.copy(imeAction = ImeAction.Done)
        } else {
            keyboardOptions
        }
    }
    val submitAction = {
        attemptedSubmit = true
        if (isValid) {
            onConfirm(fieldValue.text)
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LiquidModalGlassPanel(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .widthIn(min = 280.dp, max = 420.dp)
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} },
        shape = ContinuousRoundedCornerShape(28.dp),
        backdrop = backdrop,
        spec = LiquidGlassSpecs.Modal,
        contentModifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
    ) { surfaceBackdrop ->
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            LiquidGlassTextField(
                value = fieldValue,
                onValueChange = { updated ->
                    if (updated.text != fieldValue.text) {
                        hasInteracted = true
                    }
                    fieldValue = updated
                },
                label = label,
                placeholder = placeholder,
                supportingText = if (showError) {
                    errorText?.takeIf { it.isNotEmpty() } ?: hint
                } else {
                    hint
                },
                isError = showError,
                singleLine = singleLine,
                maxLines = maxLines,
                keyboardOptions = resolvedKeyboardOptions,
                keyboardActions = KeyboardActions(onDone = { submitAction() }),
                showPasteButton = showPasteButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!resetLabel.isNullOrBlank()) {
                LiquidCapsuleButton(
                    text = resetLabel,
                    onClick = { onReset?.invoke() ?: onConfirm("") },
                    emphasized = false,
                    backdrop = surfaceBackdrop,
                )
            }
            LiquidCapsuleButton(
                text = dismissLabel,
                onClick = onDismiss,
                emphasized = false,
                backdrop = surfaceBackdrop,
            )
            LiquidCapsuleButton(
                text = confirmLabel,
                onClick = submitAction,
                enabled = isValid || !showError,
                emphasized = true,
                backdrop = surfaceBackdrop,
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
    LiquidModalGlassPanel(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .widthIn(min = 280.dp, max = 400.dp)
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} },
        shape = ContinuousRoundedCornerShape(28.dp),
        backdrop = backdrop,
        spec = LiquidGlassSpecs.Modal,
        contentModifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
    ) { surfaceBackdrop ->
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
        LiquidGlassProgressBar(
            progress = state.progress,
            height = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!state.cancelLabel.isNullOrBlank() && onCancel != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                LiquidCapsuleButton(
                    text = state.cancelLabel,
                    onClick = onCancel,
                    emphasized = false,
                    backdrop = surfaceBackdrop,
                )
            }
        }
    }
}

/**
 * 声明式液态玻璃底部抽屉面板（带顶部拖拽指示条、跟手纵向拖拽下滑关闭与底部安全区留白）。
 */
@Composable
fun LiquidBottomSheetSurface(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    backdrop: Backdrop = LocalContentBackdrop.current,
    onDismiss: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val sheetShape = ContinuousRoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    val dragOffsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var dismissing by remember { mutableStateOf(false) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    fun settleSheetDrag(velocityY: Float) {
        val dismissCallback = currentOnDismiss
        if (dismissCallback == null || dismissing) {
            coroutineScope.launch {
                dragOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                )
            }
            return
        }

        val minThresholdPx = with(density) { 72.dp.toPx() }
        val maxThresholdPx = with(density) { 140.dp.toPx() }
        val dismissDistancePx = (sheetHeightPx * 0.28f).coerceIn(minThresholdPx, maxThresholdPx)
        val dismissVelocityPx = with(density) { 900.dp.toPx() }
        val minVelocityDragPx = with(density) { 16.dp.toPx() }
        val shouldDismiss = dragOffsetY.value >= dismissDistancePx ||
            (velocityY >= dismissVelocityPx && dragOffsetY.value > minVelocityDragPx)

        if (shouldDismiss) {
            dismissing = true
            dismissCallback()
        } else {
            coroutineScope.launch {
                dragOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                )
            }
        }
    }

    val draggableState = rememberDraggableState { delta ->
        if (currentOnDismiss == null || dismissing) return@rememberDraggableState
        val nextOffset = (dragOffsetY.value + delta).coerceAtLeast(0f)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            dragOffsetY.snapTo(nextOffset)
        }
    }

    val nestedScrollConnection = remember(density) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (currentOnDismiss == null || dismissing) return Offset.Zero
                val deltaY = available.y
                if (deltaY < 0f && dragOffsetY.value > 0f) {
                    val current = dragOffsetY.value
                    val next = (current + deltaY).coerceAtLeast(0f)
                    val consumedY = next - current
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        dragOffsetY.snapTo(next)
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (currentOnDismiss == null || dismissing) return Offset.Zero
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        dragOffsetY.snapTo(next)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (currentOnDismiss == null || dismissing) return Velocity.Zero
                if (dragOffsetY.value > 0f) {
                    settleSheetDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (currentOnDismiss == null || dismissing) return Velocity.Zero
                if (dragOffsetY.value > 0f) {
                    settleSheetDrag(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    LiquidModalGlassPanel(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .statusBarsPadding()
            .onSizeChanged { sheetHeightPx = it.height.toFloat() }
            .graphicsLayer {
                translationY = dragOffsetY.value.coerceAtLeast(0f)
            }
            .nestedScroll(nestedScrollConnection)
            .draggable(
                state = draggableState,
                orientation = Orientation.Vertical,
                enabled = onDismiss != null && !dismissing,
                onDragStopped = { velocity -> settleSheetDrag(velocity) },
            )
            .pointerInput(Unit) { detectTapGestures {} },
        shape = sheetShape,
        backdrop = backdrop,
        spec = LiquidGlassSpecs.Modal,
        contentModifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) { _ ->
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
