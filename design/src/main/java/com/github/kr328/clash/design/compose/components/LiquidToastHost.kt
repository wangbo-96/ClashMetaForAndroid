package com.github.kr328.clash.design.compose.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.glass.ContinuousCapsuleShape
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.glass.evaluateCubicBezierY
import com.github.kr328.clash.design.compose.glass.readAnimatorDurationScale
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.ui.ToastDuration
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 液态玻璃悬浮 Toast 消息模型。
 */
@Immutable
data class LiquidToastMessage(
    val id: Long,
    val message: String,
    val duration: ToastDuration = ToastDuration.Short,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

/**
 * 全局液态玻璃 Toast 队列与生命周期状态管理（兼容挂起式 `Design.showToast` 调用语义）。
 */
@Stable
class LiquidToastHostState {
    private val idGenerator = AtomicLong(1L)
    private val mutex = Mutex()
    private var activeContinuation: CancellableContinuation<Unit>? = null

    var currentToast: LiquidToastMessage? by mutableStateOf(null)
        private set

    /**
     * 非阻塞展示一条液态玻璃悬浮 Toast（匹配立即返回 + 覆盖旧提示语义），并返回本次 Toast 唯一 ID，
     * 避免阻塞业务协程循环或因 `ToastDuration.Indefinite` 长期锁死后续提示。
     */
    fun enqueue(
        message: String,
        duration: ToastDuration = ToastDuration.Short,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ): Long {
        val previousCont = activeContinuation
        activeContinuation = null
        val id = idGenerator.getAndIncrement()
        currentToast = LiquidToastMessage(
            id = id,
            message = message,
            duration = duration,
            actionLabel = actionLabel,
            onAction = onAction,
        )
        if (previousCont != null && previousCont.isActive) {
            previousCont.resume(Unit)
        }
        return id
    }

    /**
     * 展示带“详情”操作按钮的异常悬浮 Toast，点击后在 Layer 3 弹出液态玻璃错误详情对话框。
     */
    fun showExceptionToast(
        context: Context,
        scope: CoroutineScope,
        message: CharSequence,
    ): Long {
        val text = message.toString()
        return enqueue(
            message = text,
            duration = ToastDuration.Long,
            actionLabel = context.getString(R.string.detail),
            onAction = {
                scope.launch(Dispatchers.Main) {
                    context.showLiquidAlertDialog(
                        title = context.getString(R.string.error),
                        message = text,
                        positiveText = context.getString(R.string.ok),
                        cancelable = true,
                    )
                }
            },
        )
    }

    fun showExceptionToast(
        context: Context,
        scope: CoroutineScope,
        exception: Throwable,
    ): Long = showExceptionToast(context, scope, exception.message ?: "Unknown")

    /**
     * 排队展示一条液态玻璃悬浮 Toast，并在自动超时或手动关闭后恢复挂起协程。
     */
    suspend fun showToast(
        message: String,
        duration: ToastDuration = ToastDuration.Short,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        mutex.withLock {
            val toast = LiquidToastMessage(
                id = idGenerator.getAndIncrement(),
                message = message,
                duration = duration,
                actionLabel = actionLabel,
                onAction = onAction,
            )
            var capturedContinuation: CancellableContinuation<Unit>? = null
            try {
                suspendCancellableCoroutine<Unit> { continuation ->
                    capturedContinuation = continuation
                    activeContinuation = continuation
                    currentToast = toast
                    continuation.invokeOnCancellation {
                        if (currentToast?.id == toast.id) {
                            currentToast = null
                        }
                        if (activeContinuation === continuation) {
                            activeContinuation = null
                        }
                    }
                }
            } finally {
                if (currentToast?.id == toast.id) {
                    currentToast = null
                }
                if (activeContinuation === capturedContinuation) {
                    activeContinuation = null
                }
            }
        }
    }

    /**
     * 立即关闭当前正在展示的 Toast；传入 [toastId] 时仅当匹配当前 Toast 才关闭，防止过期定时器误关新提示。
     */
    fun dismiss(toastId: Long? = null) {
        if (toastId != null && currentToast?.id != toastId) return
        val cont = activeContinuation
        activeContinuation = null
        currentToast = null
        if (cont != null && cont.isActive) {
            cont.resume(Unit)
        }
    }
}

val LocalLiquidToastHostState: ProvidableCompositionLocal<LiquidToastHostState> =
    compositionLocalOf { LiquidToastHostState() }

@Composable
fun rememberLiquidToastHostState(): LiquidToastHostState = remember { LiquidToastHostState() }

/**
 * Toast 左侧发光玻璃珠状态指示点（忠实移植自 `LiquidGlassToastDrawable.LuminousDotDrawable`）。
 */
@Composable
fun LiquidLuminousDot(
    color: Color = ClashLiquidTheme.colors.toastDot,
    size: Dp = 10.5.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width * 0.5f
        val cy = this.size.height * 0.5f
        val outerR = min(this.size.width, this.size.height) * 0.5f
        val coreR = outerR * 0.66f
        if (outerR <= 0.5f) return@Canvas

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = 108f / 255f), Color.Transparent),
                center = Offset(cx, cy),
                radius = outerR,
            ),
            radius = outerR,
            center = Offset(cx, cy),
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lerp(color, Color.White, 0.34f), color),
                center = Offset(cx - coreR * 0.25f, cy - coreR * 0.25f),
                radius = (coreR * 1.3f).coerceAtLeast(1f),
            ),
            radius = coreR,
            center = Offset(cx, cy),
        )

        drawCircle(
            color = Color.White.copy(alpha = 190f / 255f),
            radius = coreR * 0.26f,
            center = Offset(cx - coreR * 0.28f, cy - coreR * 0.28f),
        )
    }
}

/**
 * 全局液态玻璃悬浮 Toast 宿主（Layer 3）：
 * - 实时采样 [LocalContentBackdrop]，呈现 iOS 26 液态玻璃折射胶囊；
 * - 忠实还原“小液珠 → S 型三次贝塞尔 `(0.34, 0.04, 0.18, 1.0)` 横向舒展 + 上浮 10dp + 文案滞后渐显”的入场动效。
 */
@Composable
fun LiquidToastHost(
    hostState: LiquidToastHostState = LocalLiquidToastHostState.current,
    modifier: Modifier = Modifier,
    bottomOffset: Dp = 20.dp,
    backdrop: Backdrop = LocalContentBackdrop.current,
) {
    val toast = hostState.currentToast ?: return
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    // 直接复用当前背景主题对应的液态玻璃色板（默认主题自动为无色透明液态玻璃）
    val toastPalette = LocalLiquidPalette.current
    // 强化零模糊场景下悬浮 Toast 的可读性底衬，防止叠在密集列表文字上方时出现“字叠字”
    val toastSpec = remember(isNight) {
        LiquidGlassSpecs.Toast.copy(
            surfaceAlphaScale = if (isNight) 0.62f else 0.58f,
            backingAlpha = if (isNight) 0.80f else 0.76f,
        )
    }

    val morphProgress = remember(toast.id) { Animatable(0f) }
    val exitAlpha = remember(toast.id) { Animatable(1f) }

    LaunchedEffect(toast.id) {
        val animScale = readAnimatorDurationScale(context)
        if (animScale <= 0f) {
            morphProgress.snapTo(1f)
        } else {
            morphProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = LinearEasing),
            )
        }

        val holdMs = when (toast.duration) {
            ToastDuration.Short -> 2200L
            ToastDuration.Long -> 3600L
            ToastDuration.Indefinite -> Long.MAX_VALUE
        }
        if (holdMs != Long.MAX_VALUE) {
            delay(holdMs)
            if (animScale > 0f) {
                exitAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180),
                )
            }
            hostState.dismiss(toast.id)
        }
    }

    val rawT = morphProgress.value
    val spreadEase = evaluateCubicBezierY(rawT, 0.34f, 0.04f, 0.18f, 1.0f)
    val stretchWave = sin(rawT * PI).toFloat() * (1f - rawT * 0.35f)
    val inv = 1f - rawT
    val riseEase = 1f - inv * inv * inv
    val textReveal = ((rawT - 0.34f) / 0.48f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = bottomOffset),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val clipPillPath = remember { Path() }

        // 使用双子项自定义 Layout：先测量内容获得自然宽高 fullW x fullH，再按当前帧贝塞尔水滴进度
        // 将独立玻璃底板固定为 Constraints.fixed(curW, curH)，并将内容严格裁切在展开中的圆角胶囊内
        Layout(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .graphicsLayer {
                    translationY = 10.dp.toPx() * (1f - riseEase)
                    alpha = exitAlpha.value
                },
            content = {
                // Child 0: 实际内容层（在绘制阶段精确裁切到当前展开的 curW x curH 胶囊内，零文字溢出）
                Row(
                    modifier = Modifier
                        // 为 TalkBack 声明礼貌实时区域，确保提示与报错消息能被读屏用户及时听见
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .drawWithContent {
                            val fullW = size.width.coerceAtLeast(1f)
                            val fullH = size.height.coerceAtLeast(1f)
                            val beadW = min(fullW, fullH * 1.08f)
                            val curW = (beadW + (fullW - beadW) * spreadEase).coerceIn(1f, fullW)
                            val squeeze = 1.8.dp.toPx() * stretchWave * 2f
                            val curH = (fullH - squeeze).coerceAtLeast(fullH * 0.84f)
                            val left = (fullW - curW) * 0.5f
                            val top = (fullH - curH) * 0.5f
                            val corner = min(curW, curH) * 0.5f

                            clipPillPath.reset()
                            clipPillPath.addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = top,
                                    right = left + curW,
                                    bottom = top + curH,
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                            )
                            clipPath(clipPillPath) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .padding(
                            start = 16.dp,
                            end = if (toast.actionLabel != null) 12.dp else 16.dp,
                            top = 11.dp,
                            bottom = 11.dp,
                        )
                        .graphicsLayer {
                            alpha = textReveal
                            scaleX = 0.90f + 0.10f * textReveal
                            scaleY = 0.94f + 0.06f * textReveal
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    LiquidLuminousDot(color = colors.toastDot, size = 10.5.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = toast.message,
                        color = colors.toastText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp,
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!toast.actionLabel.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        // 动作按钮扩充触控区高度与宽度，避免单手点击“详情/编辑”时偏出胶囊
                        val actionInteraction = remember(toast.id) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                .focusable(interactionSource = actionInteraction)
                                .clickable(
                                    role = Role.Button,
                                    interactionSource = actionInteraction,
                                    indication = null,
                                ) {
                                    val action = toast.onAction
                                    hostState.dismiss(toast.id)
                                    action?.invoke()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = toast.actionLabel,
                                color = colors.toastAction,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }

                // Child 1: 液态玻璃折射底板（严格按 curW x curH 测量，不裁切外阴影）
                Box(
                    modifier = Modifier.clashLiquidGlass(
                        shape = ContinuousCapsuleShape,
                        backdrop = backdrop,
                        palette = toastPalette,
                        spec = toastSpec,
                    )
                )
            },
        ) { measurables, constraints ->
            val contentMeasurable = measurables[0]
            val glassMeasurable = measurables[1]

            // 先探测内容自然尺寸，再计算当前帧贝塞尔水滴实时尺寸 curW x curH
            val relaxedConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val naturalPlaceable = contentMeasurable.measure(relaxedConstraints)
            val fullW = naturalPlaceable.width.coerceAtLeast(1)
            val fullH = naturalPlaceable.height.coerceAtLeast(1)

            val beadW = min(fullW.toFloat(), fullH * 1.08f)
            val curW = (beadW + (fullW - beadW) * spreadEase)
                .roundToInt()
                .coerceIn(1, fullW)
            val squeezePx = (1.8.dp.toPx() * stretchWave * 2f).roundToInt()
            val curH = (fullH - squeezePx).coerceAtLeast((fullH * 0.84f).roundToInt())

            val glassPlaceable = glassMeasurable.measure(Constraints.fixed(curW, curH))

            layout(curW, curH) {
                glassPlaceable.place(0, 0)
                val offsetX = (curW - fullW) / 2
                val offsetY = (curH - fullH) / 2
                naturalPlaceable.place(offsetX, offsetY)
            }
        }
    }
}
