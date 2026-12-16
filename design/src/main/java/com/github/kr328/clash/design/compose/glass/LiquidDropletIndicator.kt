package com.github.kr328.clash.design.compose.glass

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 仿 iOS 26 三段三次贝塞尔液态水滴物理状态机（忠实移植自 `LiquidGlassIndicatorView`）：
 * - 第一段：快速聚拢为饱满圆珠 `(0.40, 0.00, 0.20, 1.00)`；
 * - 第二段：随速度带拖尾张力顺滑滚滑 `(0.36, 0.00, 0.22, 1.00)`；
 * - 第三段：带 `y1 = 1.28` 过冲弹性回弹舒展落位 `(0.22, 1.28, 0.36, 1.00)`；
 * - 支持按压蓄势、指尖跟手横向拖拽选页与 60/120Hz `withFrameNanos` 零分配帧驱动。
 */
@Stable
class LiquidDropletState(
    internal val density: Float,
    var restInsetVerticalDp: Float = 5f,
    var maxCornerRadiusDp: Float = 20f,
) {
    private enum class MotionMode {
        Idle,
        RollingTransition,
        SpreadOnly,
        Dragging,
        Pressing,
    }

    var initialized by mutableStateOf(false)
        private set
    var currentCenterX by mutableFloatStateOf(0f)
        private set
    var currentWidth by mutableFloatStateOf(0f)
        private set
    var beadFactor by mutableFloatStateOf(0f)
        private set
    var rollPhaseRad by mutableFloatStateOf(0f)
        private set
    var smoothedVelocityX by mutableFloatStateOf(0f)
        private set
    var isDragging by mutableStateOf(false)
        private set

    internal var trackHeightPx: Float = 0f
    internal var animatorDurationScale: Float = 1f
    internal var animationToken by mutableIntStateOf(0)
        private set
    internal var isAnimating by mutableStateOf(false)
        private set

    private var motionMode: MotionMode = MotionMode.Idle
    private var animStartFrameNanos: Long = 0L
    private var animDurationNanos: Long = 450_000_000L
    private var lastFrameNanos: Long = 0L
    private var animStartCenterX: Float = 0f
    private var animStartWidth: Float = 0f
    private var animStartBeadFactor: Float = 0f
    private var targetCenterX: Float = 0f
    private var targetWidth: Float = 0f

    /**
     * 瞬间落位到指定槽位区间（初次布局、配置变化、系统“移除动画”开启或随 Pager 1:1 滑动时使用）。
     */
    fun snapTo(left: Float, right: Float) {
        if (right <= left) return
        val center = (left + right) * 0.5f
        val width = right - left
        currentCenterX = center
        currentWidth = width
        targetCenterX = center
        targetWidth = width
        beadFactor = 0f
        smoothedVelocityX = 0f
        isDragging = false
        motionMode = MotionMode.Idle
        animStartFrameNanos = 0L
        isAnimating = false
        initialized = true
    }

    /**
     * 启动三段三次贝塞尔液态切换动画（缩珠 → 滚滑 → 弹性过冲摊开）。
     * 动画时钟统一基于 Choreographer 的 `frameNanos`，并自动尊重系统“移除动画”设置（scale == 0 时立即落位）。
     */
    fun animateTo(
        left: Float,
        right: Float,
        @Suppress("UNUSED_PARAMETER") nowMs: Long = 0L,
    ) {
        if (right <= left) return
        if (!initialized || animatorDurationScale <= 0f) {
            snapTo(left, right)
            return
        }

        val newCenter = (left + right) * 0.5f
        val newWidth = right - left
        val distance = abs(newCenter - currentCenterX)

        animStartFrameNanos = 0L
        animStartCenterX = currentCenterX
        animStartWidth = currentWidth
        animStartBeadFactor = beadFactor
        targetCenterX = newCenter
        targetWidth = newWidth
        isDragging = false

        val baseDurationMs = if (distance < density * 8f) {
            motionMode = MotionMode.SpreadOnly
            250L
        } else {
            val slotsMoved = (distance / newWidth.coerceAtLeast(1f)).coerceIn(1f, 3f)
            motionMode = MotionMode.RollingTransition
            440L + ((slotsMoved - 1f) * 55f).toLong()
        }
        val effectiveScale = animatorDurationScale.coerceIn(0.1f, 5f)
        animDurationNanos = (baseDurationMs * effectiveScale * 1_000_000f)
            .toLong()
            .coerceAtLeast(16_000_000L)
        startAnimationLoop()
    }

    /**
     * 按住横向拖动时聚拢为紧贴指尖滚动的小液珠。
     */
    fun dragTo(centerX: Float, slotWidth: Float, minLeft: Float, maxRight: Float) {
        if (slotWidth <= 0f) return
        val beadW = computeBeadWidth(slotWidth)
        val half = beadW * 0.5f
        val clampedCenter = centerX.coerceIn(
            minLeft + half,
            (maxRight - half).coerceAtLeast(minLeft + half)
        )

        targetCenterX = clampedCenter
        targetWidth = slotWidth
        isDragging = true
        motionMode = MotionMode.Dragging
        if (!initialized || animatorDurationScale <= 0f) {
            currentCenterX = clampedCenter
            currentWidth = beadW
            beadFactor = 1f
            smoothedVelocityX = 0f
            initialized = true
            if (animatorDurationScale <= 0f) {
                isAnimating = false
                return
            }
        }
        startAnimationLoop()
    }

    /**
     * 手指轻按蓄势交互：按下时向内微微聚拢，松开未切换时回弹摊开。
     */
    fun setPressing(pressing: Boolean) {
        if (!initialized) return
        if (pressing) {
            if (animatorDurationScale <= 0f) return
            if (motionMode == MotionMode.Idle || motionMode == MotionMode.SpreadOnly) {
                motionMode = MotionMode.Pressing
                startAnimationLoop()
            }
        } else if (motionMode == MotionMode.Pressing) {
            animateTo(targetCenterX - targetWidth * 0.5f, targetCenterX + targetWidth * 0.5f)
        }
    }

    /**
     * 兜底中止拖拽/按压状态并回落至静止态（当手势被弹窗或系统手势打断且轨道尺寸尚未就绪时调用）。
     */
    internal fun cancelInteractionToRest() {
        isDragging = false
        if (targetWidth > 0f && initialized) {
            animateTo(targetCenterX - targetWidth * 0.5f, targetCenterX + targetWidth * 0.5f)
            return
        }
        beadFactor = 0f
        smoothedVelocityX = 0f
        motionMode = MotionMode.Idle
        isAnimating = false
    }

    /**
     * 计算指定槽位 `[slotLeft, slotRight]` 当前受液滴中心覆盖的接近度 `[0f, 1f]`，
     * 用于平滑插值文字/图标高亮色与轻弹微缩放。
     */
    fun proximityForSlot(slotLeft: Float, slotRight: Float): Float {
        if (!initialized) return 0f
        val span = (slotRight - slotLeft).coerceAtLeast(1f)
        val slotCenter = (slotLeft + slotRight) * 0.5f
        return (1f - abs(currentCenterX - slotCenter) / span).coerceIn(0f, 1f)
    }

    /**
     * 计算聚珠态目标圆珠直径（约原聚珠尺寸的 0.5 倍），保证在各轨道高度下均呈轻巧正圆。
     */
    internal fun computeBeadDiameter(trackHeightPx: Float = this.trackHeightPx): Float {
        val restHeight = (trackHeightPx - density * restInsetVerticalDp * 2f)
            .coerceAtLeast(density * 24f)
        return (restHeight * 0.56f).coerceAtLeast(density * 18f)
    }

    /**
     * 计算当前帧水滴实际高度：静止态（`beadFactor = 0`）保持原胶囊高度不变，
     * 聚珠态（`beadFactor = 1`）平滑收缩为直径约原来一半的圆珠高度，且始终在轨道内垂直居中。
     */
    internal fun computeCurrentHeightPx(trackHeightPx: Float): Float {
        val restHeight = (trackHeightPx - density * restInsetVerticalDp * 2f).coerceAtLeast(2f)
        val beadHeight = computeBeadDiameter(trackHeightPx).coerceAtMost(restHeight)
        val maxHeight = (trackHeightPx - density * 4.0f).coerceAtLeast(2f)
        return lerpFloat(restHeight, beadHeight, beadFactor.coerceIn(0f, 1f))
            .coerceIn(2f, maxHeight)
    }

    private fun computeBeadWidth(slotWidth: Float): Float {
        val idealBead = computeBeadDiameter()
        val maxForSlot = (slotWidth * 0.48f).coerceAtLeast(density * 18f)
        return idealBead.coerceAtMost(maxForSlot)
    }

    private fun startAnimationLoop() {
        if (!isAnimating) {
            lastFrameNanos = 0L
            isAnimating = true
            animationToken++
        }
    }

    internal fun stepFrame(frameNanos: Long): Boolean {
        val dt = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            (((frameNanos - lastFrameNanos) / 1_000_000f).coerceIn(1f, 32f)) / 1000f
        }
        lastFrameNanos = frameNanos

        val prevCenterX = currentCenterX
        var finished = false

        when (motionMode) {
            MotionMode.RollingTransition -> {
                if (animStartFrameNanos == 0L) {
                    animStartFrameNanos = frameNanos
                }
                val elapsedNanos = (frameNanos - animStartFrameNanos).coerceAtLeast(0L)
                val rawT = (elapsedNanos.toDouble() / animDurationNanos.toDouble())
                    .toFloat()
                    .coerceIn(0f, 1f)
                val beadW = computeBeadWidth(targetWidth)
                val totalDelta = targetCenterX - animStartCenterX

                val shrinkEnd = if (animStartBeadFactor > 0.7f) 0.08f else 0.25f
                val rollEnd = 0.72f

                if (rawT < shrinkEnd) {
                    val u = rawT / shrinkEnd
                    val k = evaluateCubicBezierY(u, 0.40f, 0.00f, 0.20f, 1.00f)
                    currentWidth = lerpFloat(animStartWidth, beadW, k)
                    currentCenterX = animStartCenterX + totalDelta * (0.06f * k * k)
                    beadFactor = lerpFloat(animStartBeadFactor, 1f, k)
                } else if (rawT < rollEnd) {
                    val u = (rawT - shrinkEnd) / (rollEnd - shrinkEnd)
                    val k = evaluateCubicBezierY(u, 0.36f, 0.00f, 0.22f, 1.00f)
                    currentCenterX = lerpFloat(animStartCenterX + totalDelta * 0.06f, targetCenterX, k)
                    val stretch = 1f + 0.10f * sin(u * PI).toFloat()
                    currentWidth = beadW * stretch
                    beadFactor = 1f
                } else {
                    val u = ((rawT - rollEnd) / (1f - rollEnd)).coerceIn(0f, 1f)
                    val spread = evaluateCubicBezierY(u, 0.22f, 1.28f, 0.36f, 1.00f)
                    val relax = evaluateCubicBezierY(u, 0.25f, 0.10f, 0.25f, 1.00f)
                    currentCenterX = targetCenterX
                    currentWidth = lerpFloat(beadW, targetWidth, spread).coerceAtLeast(beadW * 0.9f)
                    beadFactor = (1f - relax).coerceIn(0f, 1f)
                }

                if (rawT >= 1f) {
                    currentCenterX = targetCenterX
                    currentWidth = targetWidth
                    beadFactor = 0f
                    smoothedVelocityX = 0f
                    motionMode = MotionMode.Idle
                    finished = true
                }
            }

            MotionMode.SpreadOnly -> {
                if (animStartFrameNanos == 0L) {
                    animStartFrameNanos = frameNanos
                }
                val elapsedNanos = (frameNanos - animStartFrameNanos).coerceAtLeast(0L)
                val rawT = (elapsedNanos.toDouble() / animDurationNanos.toDouble())
                    .toFloat()
                    .coerceIn(0f, 1f)
                val spread = evaluateCubicBezierY(rawT, 0.22f, 1.24f, 0.36f, 1.00f)
                val relax = evaluateCubicBezierY(rawT, 0.25f, 0.10f, 0.25f, 1.00f)
                currentCenterX = lerpFloat(animStartCenterX, targetCenterX, relax)
                currentWidth = lerpFloat(animStartWidth, targetWidth, spread)
                beadFactor = lerpFloat(animStartBeadFactor, 0f, relax)

                if (rawT >= 1f) {
                    currentCenterX = targetCenterX
                    currentWidth = targetWidth
                    beadFactor = 0f
                    smoothedVelocityX = 0f
                    motionMode = MotionMode.Idle
                    finished = true
                }
            }

            MotionMode.Dragging -> {
                val beadW = computeBeadWidth(targetWidth)
                val followLerp = (dt * 24f).coerceAtMost(1f)
                val shapeLerp = (dt * 18f).coerceAtMost(1f)
                currentCenterX += (targetCenterX - currentCenterX) * followLerp
                currentWidth += (beadW - currentWidth) * shapeLerp
                beadFactor += (1f - beadFactor) * shapeLerp

                // 手指停稳且液珠已完全收敛后主动停止帧循环，彻底消除 Dragging 态 120Hz 永久空转
                if (abs(targetCenterX - currentCenterX) < 0.25f &&
                    abs(beadW - currentWidth) < 0.25f &&
                    abs(1f - beadFactor) < 0.005f
                ) {
                    currentCenterX = targetCenterX
                    currentWidth = beadW
                    beadFactor = 1f
                    smoothedVelocityX = 0f
                    finished = true
                }
            }

            MotionMode.Pressing -> {
                val pressedWidth = targetWidth * 0.88f
                val lerpStep = (dt * 18f).coerceAtMost(1f)
                currentWidth += (pressedWidth - currentWidth) * lerpStep
                beadFactor += (0.38f - beadFactor) * lerpStep
                if (abs(pressedWidth - currentWidth) < 0.4f && abs(0.38f - beadFactor) < 0.01f) {
                    currentWidth = pressedWidth
                    beadFactor = 0.38f
                    smoothedVelocityX = 0f
                    finished = true
                }
            }

            MotionMode.Idle -> {
                finished = true
            }
        }

        val deltaX = currentCenterX - prevCenterX
        val instantVelocityX = deltaX / dt.coerceAtLeast(0.001f)
        if (!finished) {
            smoothedVelocityX += (instantVelocityX - smoothedVelocityX) * (dt * 18f).coerceAtMost(1f)
        }

        val beadRadius = (computeBeadWidth(targetWidth) * 0.5f).coerceAtLeast(10f)
        rollPhaseRad = (rollPhaseRad + deltaX / beadRadius) % (2f * PI.toFloat())

        if (finished) {
            isAnimating = false
        }
        return !finished
    }
}

internal fun readAnimatorDurationScale(context: Context): Float {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }.getOrDefault(1f)
}

@Composable
fun rememberLiquidDropletState(
    restInsetVertical: Dp = 5.dp,
    maxCornerRadius: Dp = 20.dp,
): LiquidDropletState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current.density
    val state = remember(density, restInsetVertical, maxCornerRadius) {
        LiquidDropletState(
            density = density,
            restInsetVerticalDp = restInsetVertical.value,
            maxCornerRadiusDp = maxCornerRadius.value,
        ).apply {
            animatorDurationScale = readAnimatorDurationScale(context)
        }
    }

    // 仅在界面恢复前台时同步系统“移除动画 / 动画时长缩放”设置，避免热路径每帧查询 Settings
    DisposableEffect(lifecycleOwner, context, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                state.animatorDurationScale = readAnimatorDurationScale(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return state
}

/**
 * 独立的三次贝塞尔液态水滴指示器绘制层：
 * 既可单独挂载在自定义槽位轨道（如策略组横向滚动标签栏）中，也可配合 [LiquidDropletTrack] 叠加内层透镜折射。
 */
@Composable
fun LiquidDropletIndicator(
    state: LiquidDropletState,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    overlayOnLens: Boolean = false,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val density = LocalDensity.current.density

    LaunchedEffect(state, state.animationToken) {
        while (state.isAnimating) {
            val keepGoing = withFrameNanos { frameNanos ->
                state.stepFrame(frameNanos)
            }
            if (!keepGoing) break
        }
    }

    val dropletPath = remember { Path() }
    val shadowPath = remember { Path() }
    val outerRimPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size -> state.trackHeightPx = size.height.toFloat() }
    ) {
        if (!state.initialized || size.height <= 0f || state.currentWidth <= 1f) return@Canvas

        val w = size.width
        val h = size.height
        val bead = state.beadFactor
        val currentHeight = state.computeCurrentHeightPx(h)

        val halfWidth = state.currentWidth * 0.5f
        val left = (state.currentCenterX - halfWidth).coerceAtLeast(density * 2.5f)
        val right = (state.currentCenterX + halfWidth).coerceAtMost(w - density * 2.5f)
        val top = (h - currentHeight) * 0.5f
        val bottom = top + currentHeight

        val pillWidth = (right - left).coerceAtLeast(2f)
        val pillHeight = (bottom - top).coerceAtLeast(2f)

        val restRadius = min(pillHeight * 0.5f, density * state.maxCornerRadiusDp)
        val beadRadius = min(pillWidth, pillHeight) * 0.5f
        val radius = lerpFloat(restRadius, beadRadius, bead)
        val velocityBias = (state.smoothedVelocityX / (density * 1100f)).coerceIn(-1f, 1f)

        // 1. 柔和双层接触阴影（叠加在透镜上方时由独立的 LiquidDropletContactShadow 绘制在文字底层，避免遮灰文字）
        if (!overlayOnLens) {
            drawDropletContactShadow(
                shadowPath = shadowPath,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                radius = radius,
                bead = bead,
                velocityBias = velocityBias,
                density = density,
                isNight = isNight,
                isClearHighlight = isClearHighlight,
                primaryColor = colors.primary,
            )
        }

        // 2. 主三次贝塞尔液滴轮廓与极清澈高通透水晶体（去除厚重白雾与灰暗晕染）
        buildLiquidDropletPath(
            outPath = dropletPath,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            cornerRadius = radius,
            bead = bead,
            velocityBias = velocityBias,
            density = density,
        )

        val bodyTop: Color
        val bodyMid: Color
        val bodyBottom: Color
        if (isClearHighlight) {
            // 100% 高通透清澈水晶：中心完全通透（0% 乳白遮挡），仅靠上下极微镜面反光与内弧玻璃壁折射呈现立体水滴感
            if (overlayOnLens) {
                if (isNight) {
                    bodyTop = Color.White.copy(alpha = (if (emphasized) 34f else 24f + 10f * bead) / 255f)
                    bodyMid = Color.Transparent
                    bodyBottom = Color(0xFFE2E8F0).copy(alpha = (if (emphasized) 24f else 18f + 8f * bead) / 255f)
                } else {
                    bodyTop = Color.White.copy(alpha = (if (emphasized) 42f else 32f + 12f * bead) / 255f)
                    bodyMid = Color.Transparent
                    bodyBottom = Color(0xFF64748B).copy(alpha = (if (emphasized) 22f else 16f + 6f * bead) / 255f)
                }
            } else {
                // 非 AGSL 透镜档位（Lightweight）同样保持高通透玻璃感，拒绝实心白塑料
                if (isNight) {
                    bodyTop = Color.White.copy(alpha = (54f + 14f * bead) / 255f)
                    bodyMid = Color.White.copy(alpha = (14f + 6f * bead) / 255f)
                    bodyBottom = Color(0xFFE2E8F0).copy(alpha = (38f + 12f * bead) / 255f)
                } else {
                    bodyTop = Color.White.copy(alpha = (92f - 18f * bead) / 255f)
                    bodyMid = Color.White.copy(alpha = (22f - 10f * bead).coerceAtLeast(0f) / 255f)
                    bodyBottom = Color(0xFF94A3B8).copy(alpha = (28f + 8f * bead) / 255f)
                }
            }
        } else if (emphasized) {
            bodyTop = lerp(colors.primary, Color.White, 0.24f)
                .copy(alpha = ((224f + 22f * bead).coerceAtMost(255f)) / 255f)
            bodyMid = colors.primary
                .copy(alpha = ((204f + 26f * bead).coerceAtMost(245f)) / 255f)
            bodyBottom = lerp(colors.primary, Color.Black, if (isNight) 0.16f else 0.08f)
                .copy(alpha = ((226f + 20f * bead).coerceAtMost(255f)) / 255f)
        } else if (isNight) {
            bodyTop = lerp(Color.White, colors.primary, 0.34f)
                .copy(alpha = (80f + 28f * bead) / 255f)
            bodyMid = colors.primary.copy(alpha = (46f + 18f * bead) / 255f)
            bodyBottom = lerp(colors.primaryContainer, colors.primary, 0.48f)
                .copy(alpha = (86f + 28f * bead) / 255f)
        } else {
            bodyTop = lerp(Color.White, colors.primaryContainer, 0.42f)
                .copy(alpha = (178f + 28f * bead) / 255f)
            bodyMid = colors.primaryContainer.copy(alpha = (112f + 24f * bead) / 255f)
            bodyBottom = lerp(Color.White, colors.primary, 0.18f)
                .copy(alpha = (154f + 28f * bead) / 255f)
        }

        drawPath(
            path = dropletPath,
            brush = Brush.verticalGradient(
                0f to bodyTop,
                0.52f to bodyMid,
                1f to bodyBottom,
                startY = top,
                endY = bottom,
            ),
        )

        // 3. 立体弧面玻璃内壁弯月面（仅沿边缘约 2dp 形成真实凸透镜壁厚折光，中心 100% 全透明）+ 顶部镜面高光弧
        clipPath(dropletPath) {
            // 3a. 凸透镜边缘弯月面折光带（被 dropletPath 裁剪后仅显示内侧 1.9dp 晶莹玻璃壁厚）
            if (isClearHighlight) {
                val meniscusBrush = if (isNight) {
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = (72f + 20f * bead) / 255f),
                        0.45f to Color(0xFFCBD5E1).copy(alpha = 20f / 255f),
                        1f to Color.White.copy(alpha = (54f + 16f * bead) / 255f),
                        startY = top,
                        endY = bottom,
                    )
                } else {
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = (128f + 22f * bead) / 255f),
                        0.45f to Color(0xFF64748B).copy(alpha = (34f + 10f * bead) / 255f),
                        0.82f to Color(0xFF334155).copy(alpha = (46f + 12f * bead) / 255f),
                        1f to Color.White.copy(alpha = (88f + 18f * bead) / 255f),
                        startY = top,
                        endY = bottom,
                    )
                }
                val meniscusWidth = min(density * 3.8f, pillHeight * 0.14f)
                drawPath(
                    path = dropletPath,
                    brush = meniscusBrush,
                    style = Stroke(width = meniscusWidth, join = StrokeJoin.Round),
                )
            }

            // 3b. 滚动液珠反光点（极轻盈，不遮挡中心文字/底层卡片）
            val glossScale = if (overlayOnLens) 0.42f else 0.78f
            val cx = (left + right) * 0.5f
            val rollOffsetX = sin(state.rollPhaseRad) * (pillWidth * 0.18f * bead) +
                velocityBias * pillWidth * 0.16f
            val rollOffsetY = (0.18f + 0.06f * cos(state.rollPhaseRad) * bead) * pillHeight
            val glowRadius = max(pillWidth * 0.42f, pillHeight * 0.52f).coerceAtLeast(1f)

            drawPath(
                path = dropletPath,
                brush = Brush.radialGradient(
                    0f to Color.White.copy(
                        alpha = ((if (isNight) 44f + 24f * bead else 64f + 24f * bead) * glossScale) / 255f
                    ),
                    0.50f to Color.White.copy(
                        alpha = ((if (isNight) 8f else 10f) * glossScale) / 255f
                    ),
                    1f to Color.Transparent,
                    center = Offset(cx + rollOffsetX, top + rollOffsetY),
                    radius = glowRadius,
                ),
            )

            // 4. 顶部细窄弧面镜面高光带（凸起玻璃顶部反光）
            val domeInsetX = min(density * 6f, pillWidth * 0.18f)
            val domeTop = top + density * 1.1f
            val domeBottom = top + min(pillHeight * 0.22f, density * 9.5f)
            if (domeBottom > domeTop && right - left > domeInsetX * 2f) {
                val domeCorner = radius * 0.65f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(
                                alpha = ((if (isNight) 68f + 24f * bead else 118f + 24f * bead) * (if (overlayOnLens) 0.72f else 1f)) / 255f
                            ),
                            Color.Transparent,
                        ),
                        startY = domeTop,
                        endY = domeBottom,
                    ),
                    topLeft = Offset(left + domeInsetX, domeTop),
                    size = Size(right - left - domeInsetX * 2f, domeBottom - domeTop),
                    cornerRadius = CornerRadius(domeCorner, domeCorner),
                )
            }
        }

        // 5. 单层发丝级菲涅尔玻璃描边（浅色模式下使用通透冷岩灰折光边，勾勒清晰玻璃边缘且绝不发白发厚）
        val outerStrokeWidth = density * (if (isClearHighlight && !isNight) 0.74f else if (isClearHighlight && emphasized) 0.72f else 0.64f)
        val halfStroke = outerStrokeWidth * 0.5f
        buildLiquidDropletPath(
            outPath = outerRimPath,
            left = left + halfStroke,
            top = top + halfStroke,
            right = right - halfStroke,
            bottom = bottom - halfStroke,
            cornerRadius = (radius - halfStroke).coerceAtLeast(2f),
            bead = bead,
            velocityBias = velocityBias,
            density = density,
        )
        val outerRimBrush = if (isClearHighlight && !isNight) {
            Brush.linearGradient(
                0f to Color.White.copy(alpha = (162f + 22f * bead).coerceAtMost(196f) / 255f),
                0.38f to Color(0xFF475569).copy(alpha = (if (emphasized) 72f else 60f) / 255f),
                0.78f to Color(0xFF334155).copy(alpha = (if (emphasized) 86f else 72f) / 255f),
                1f to Color(0xFF64748B).copy(alpha = (if (emphasized) 66f else 54f) / 255f),
                start = Offset(left, top),
                end = Offset(right, bottom),
            )
        } else {
            val outerRimMidColor = if (isClearHighlight) {
                Color(0xFFCBD5E1).copy(alpha = (if (emphasized) 64f else 48f) / 255f)
            } else {
                colors.primary.copy(alpha = (if (isNight) 58f else 44f) / 255f)
            }
            Brush.linearGradient(
                0f to Color.White.copy(
                    alpha = (if (isNight) 106f + 28f * bead else 118f + 24f * bead).coerceAtMost(165f) / 255f
                ),
                0.5f to outerRimMidColor,
                1f to Color.White.copy(
                    alpha = (if (isNight) 80f + 24f * bead else 92f + 22f * bead).coerceAtMost(140f) / 255f
                ),
                start = Offset(left, top),
                end = Offset(right, bottom),
            )
        }
        drawPath(
            path = outerRimPath,
            brush = outerRimBrush,
            style = Stroke(width = outerStrokeWidth, join = StrokeJoin.Round),
        )
    }
}

/**
 * 独立于文字与透镜层的液滴悬浮底影：绘制在轨道槽位底层，使液滴胶囊在浅色背景上也有自然浮起层次，且绝不蒙灰前景文字。
 */
@Composable
internal fun LiquidDropletContactShadow(
    state: LiquidDropletState,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val density = LocalDensity.current.density
    val shadowPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (!state.initialized || size.height <= 0f || state.currentWidth <= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val bead = state.beadFactor
        val currentHeight = state.computeCurrentHeightPx(h)
        val halfWidth = state.currentWidth * 0.5f

        val left = (state.currentCenterX - halfWidth).coerceAtLeast(density * 2.5f)
        val right = (state.currentCenterX + halfWidth).coerceAtMost(w - density * 2.5f)
        val top = (h - currentHeight) * 0.5f
        val bottom = top + currentHeight
        val pillWidth = (right - left).coerceAtLeast(2f)
        val pillHeight = (bottom - top).coerceAtLeast(2f)
        val restRadius = min(pillHeight * 0.5f, density * state.maxCornerRadiusDp)
        val beadRadius = min(pillWidth, pillHeight) * 0.5f
        val radius = lerpFloat(restRadius, beadRadius, bead)
        val velocityBias = (state.smoothedVelocityX / (density * 1100f)).coerceIn(-1f, 1f)

        drawDropletContactShadow(
            shadowPath = shadowPath,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            radius = radius,
            bead = bead,
            velocityBias = velocityBias,
            density = density,
            isNight = isNight,
            isClearHighlight = isClearHighlight,
            primaryColor = colors.primary,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDropletContactShadow(
    shadowPath: Path,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radius: Float,
    bead: Float,
    velocityBias: Float,
    density: Float,
    isNight: Boolean,
    isClearHighlight: Boolean,
    primaryColor: Color,
) {
    // 外层极轻柔环境悬浮影（小圆珠态微缩投影偏移，贴合半尺寸圆珠比例不显松散）
    val outerOffsetY = density * (2.0f - 0.3f * bead)
    buildLiquidDropletPath(
        outPath = shadowPath,
        left = left - density * 0.3f,
        top = top + outerOffsetY - density * 0.4f,
        right = right + density * 0.3f,
        bottom = bottom + outerOffsetY + density * 0.5f,
        cornerRadius = radius + density * 0.4f,
        bead = bead,
        velocityBias = velocityBias,
        density = density,
    )
    val outerColor = when {
        isNight -> Color.Black.copy(alpha = (26f + 12f * bead) / 255f)
        isClearHighlight -> Color(0xFF0F172A).copy(alpha = (10f + 6f * bead) / 255f)
        else -> primaryColor.copy(alpha = (14f + 10f * bead) / 255f)
    }
    drawPath(path = shadowPath, color = outerColor)

    // 内层紧贴玻璃下缘的轻接触影，让全透明水滴在浅底上也有清晰浮起轮廓
    val innerOffsetY = density * (1.1f - 0.2f * bead)
    buildLiquidDropletPath(
        outPath = shadowPath,
        left = left + density * 0.7f,
        top = top + innerOffsetY,
        right = right - density * 0.7f,
        bottom = bottom + innerOffsetY + density * 0.2f,
        cornerRadius = radius,
        bead = bead,
        velocityBias = velocityBias,
        density = density,
    )
    val innerColor = when {
        isNight -> Color.Black.copy(alpha = (34f + 16f * bead) / 255f)
        isClearHighlight -> Color(0xFF0F172A).copy(alpha = (16f + 8f * bead) / 255f)
        else -> primaryColor.copy(alpha = (20f + 12f * bead) / 255f)
    }
    drawPath(path = shadowPath, color = innerColor)
}

/**
 * 完整的等宽分段液态玻璃轨道（供底部 4 页签悬浮导航栏、首页 3 段模式条直接复用）：
 * - 完整支持点击三段贝塞尔滚滑、按压蓄势、按住横向拖拽滑珠选页与重复点击回调；
 * - 在 Android 13+ ([GlassRenderTier.FullRefraction]) 下通过内层嵌套 `itemsBackdrop` + `lens`
 *   对下方图标与文案施加实时透镜放大折光与轻微边缘色散，复刻 iOS 26 悬浮胶囊滚珠物理观感。
 */
@Composable
fun LiquidDropletTrack(
    itemCount: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onReselect: ((Int) -> Unit)? = null,
    state: LiquidDropletState = rememberLiquidDropletState(),
    emphasized: Boolean = false,
    horizontalPadding: Dp = 4.dp,
    slotHorizontalInset: Dp = 0.dp,
    backdrop: Backdrop = emptyBackdrop(),
    enableNestedLensRefraction: Boolean = true,
    itemContentDescriptions: ((Int) -> String?)? = null,
    itemContent: @Composable (index: Int, proximity: Float, swell: Float) -> Unit,
) {
    if (itemCount <= 0) return

    val densityObj = LocalDensity.current
    val glassTier = LocalGlassRenderTier.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val padPx = with(densityObj) { horizontalPadding.toPx() }
    val rawSlotInsetPx = with(densityObj) { slotHorizontalInset.toPx() }.coerceAtLeast(0f)
    var trackSize by remember { mutableStateOf(IntSize.Zero) }

    val currentSelectedIndex by rememberUpdatedState(selectedIndex.coerceIn(0, itemCount - 1))
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnReselect by rememberUpdatedState(onReselect)

    fun effectiveSlotInset(slotW: Float): Float {
        return rawSlotInsetPx.coerceIn(0f, (slotW * 0.24f).coerceAtLeast(0f))
    }

    // RTL 环境下 Compose Row 从右向左排布槽位，需在逻辑索引与物理视觉槽位间做镜像换算
    fun visualSlotIndex(logicalIndex: Int): Int {
        return if (isRtl) (itemCount - 1 - logicalIndex) else logicalIndex
    }

    fun logicalSlotIndex(visualIndex: Int): Int {
        return if (isRtl) (itemCount - 1 - visualIndex) else visualIndex
    }

    fun settleBackToCurrentSlot() {
        val totalW = trackSize.width.toFloat()
        val contentW = (totalW - padPx * 2f).coerceAtLeast(0f)
        if (contentW <= 0f) {
            state.cancelInteractionToRest()
            return
        }
        val slotW = contentW / itemCount.toFloat()
        val inset = effectiveSlotInset(slotW)
        val visualIdx = visualSlotIndex(currentSelectedIndex)
        val curLeft = padPx + slotW * visualIdx + inset
        val curRight = padPx + slotW * (visualIdx + 1) - inset
        state.animateTo(curLeft, curRight)
    }

    fun triggerSlotSelection(targetIndex: Int) {
        val totalW = trackSize.width.toFloat()
        val contentW = (totalW - padPx * 2f).coerceAtLeast(0f)
        if (contentW > 0f) {
            val slotW = contentW / itemCount.toFloat()
            val inset = effectiveSlotInset(slotW)
            val visualIdx = visualSlotIndex(targetIndex)
            val left = padPx + slotW * visualIdx + inset
            val right = padPx + slotW * (visualIdx + 1) - inset
            state.animateTo(left, right)
        }
        if (targetIndex == currentSelectedIndex) {
            currentOnReselect?.invoke(targetIndex)
        } else {
            currentOnSelect(targetIndex)
        }
    }

    // 外部 selectedIndex、布局方向或尺寸变化时自动校准或触发滚滑动效
    LaunchedEffect(trackSize.width, currentSelectedIndex, itemCount, rawSlotInsetPx, isRtl) {
        val totalW = trackSize.width.toFloat()
        val contentW = (totalW - padPx * 2f).coerceAtLeast(0f)
        if (contentW <= 0f) return@LaunchedEffect
        val slotW = contentW / itemCount.toFloat()
        val inset = effectiveSlotInset(slotW)
        val visualIdx = visualSlotIndex(currentSelectedIndex)
        val left = padPx + slotW * visualIdx + inset
        val right = padPx + slotW * (visualIdx + 1) - inset
        if (!state.initialized) {
            state.snapTo(left, right)
        } else if (!state.isDragging) {
            state.animateTo(left, right)
        }
    }

    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val useDropletLens = enableNestedLensRefraction &&
        (!emphasized || isClearHighlight) &&
        glassTier.usesLensRefraction
    // 只录制纯透明底的图标与文字层（不含任何乳白水滴填充），再与背后真实页面 backdrop 合成，
    // 这样水滴滑过图标和文字时能同时产生真实折射与彩虹色散，且零白雾叠加、中心字迹 1:1 锐利
    val itemsOnlyBackdrop = if (useDropletLens) rememberLayerBackdrop() else null
    val dropletLensBackdrop: Backdrop = when {
        itemsOnlyBackdrop != null && backdrop !== emptyBackdrop() ->
            rememberCombinedBackdrop(backdrop, itemsOnlyBackdrop)
        itemsOnlyBackdrop != null -> itemsOnlyBackdrop
        else -> emptyBackdrop()
    }

    Box(
        modifier = modifier
            .onSizeChanged {
                trackSize = it
                state.trackHeightPx = it.height.toFloat()
            }
            .pointerInput(itemCount, padPx, rawSlotInsetPx, isRtl) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val totalW = size.width.toFloat()
                    val contentW = (totalW - padPx * 2f).coerceAtLeast(1f)
                    val slotW = contentW / itemCount.toFloat()
                    val inset = effectiveSlotInset(slotW)
                    val pillRestW = (slotW - inset * 2f).coerceAtLeast(1f)

                    val downX = down.position.x
                    val downY = down.position.y
                    var dragging = false
                    var lastX = downX
                    var settled = false
                    state.setPressing(true)

                    // 用 try/finally 兜底：无论被弹窗、系统返回还是协程取消打断，都必定退出拖拽并回落静止态
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break

                            val liftedCleanly = change.changedToUp()
                            val liftedOrCancelled = change.changedToUpIgnoreConsumed()

                            if (liftedOrCancelled) {
                                state.setPressing(false)
                                // 指针被系统或父容器取消（非正常抬手）时一律回弹原槽位，不误触切页
                                val cancelled = !liftedCleanly || (!dragging && change.isConsumed)
                                if (cancelled) {
                                    settleBackToCurrentSlot()
                                } else {
                                    val clampedX = lastX.coerceIn(padPx, padPx + contentW)
                                    val visualIndex = ((clampedX - padPx) / slotW)
                                        .toInt()
                                        .coerceIn(0, itemCount - 1)
                                    triggerSlotSelection(logicalSlotIndex(visualIndex))
                                }
                                settled = true
                                break
                            }

                            if (!dragging && change.isConsumed) {
                                state.setPressing(false)
                                settleBackToCurrentSlot()
                                settled = true
                                break
                            }

                            val currentX = change.position.x
                            val currentY = change.position.y
                            val dx = abs(currentX - downX)
                            val dy = abs(currentY - downY)

                            // 纵向或斜向滚动手势主动让渡给父级列表，避免劫持页面上下滑动
                            if (!dragging && dy > touchSlop && dy > dx * 1.15f) {
                                state.setPressing(false)
                                settleBackToCurrentSlot()
                                settled = true
                                break
                            }

                            lastX = currentX
                            if (!dragging && dx > touchSlop && dx > dy * 1.2f) {
                                dragging = true
                            }
                            if (dragging) {
                                change.consume()
                                val clampedX = lastX.coerceIn(padPx + inset, padPx + contentW - inset)
                                state.dragTo(
                                    centerX = clampedX,
                                    slotWidth = pillRestW,
                                    minLeft = padPx + inset,
                                    maxRight = padPx + contentW - inset,
                                )
                            }
                        }
                    } finally {
                        if (!settled) {
                            state.setPressing(false)
                            settleBackToCurrentSlot()
                        }
                    }
                }
            }
    ) {
        // 非 AGSL 透镜档位（Android 12 及以下 / 轻量透明 / 关闭）：液滴画在图标和文字底层；
        // 开启 AGSL 透镜时，先在底层画悬浮接触影，托起液滴轮廓而不蒙灰前景文字
        if (!useDropletLens) {
            LiquidDropletIndicator(
                state = state,
                emphasized = emphasized,
                overlayOnLens = false,
            )
        } else {
            LiquidDropletContactShadow(state = state)
        }

        // 槽位图标与文字层：开启透镜时单独录制进纯透明底 itemsOnlyBackdrop（零实白遮挡，卡片与壁纸 100% 穿透）
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (itemsOnlyBackdrop != null) {
                        Modifier.layerBackdrop(itemsOnlyBackdrop)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val totalW = trackSize.width.toFloat()
            val contentW = (totalW - padPx * 2f).coerceAtLeast(1f)
            val slotW = contentW / itemCount.toFloat()
            val focusRingColor = colors.primary.copy(alpha = if (isNight) 0.88f else 0.80f)

            for (index in 0 until itemCount) {
                val visualIdx = visualSlotIndex(index)
                val slotLeft = padPx + slotW * visualIdx
                val slotRight = slotLeft + slotW
                val slotSelected = index == currentSelectedIndex
                val slotDescription = itemContentDescriptions?.invoke(index)
                val slotInteraction = remember(index) { MutableInteractionSource() }
                val slotFocused by slotInteraction.collectIsFocusedAsState()

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusable(interactionSource = slotInteraction)
                        .drawWithCache {
                            val insetPx = 3.dp.toPx()
                            val strokePx = 1.75.dp.toPx()
                            val rectW = (size.width - insetPx * 2f).coerceAtLeast(1f)
                            val rectH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                            val ringRadius = min(rectH * 0.5f, 18.dp.toPx())
                            val ringStroke = Stroke(width = strokePx)
                            onDrawWithContent {
                                drawContent()
                                if (slotFocused) {
                                    drawRoundRect(
                                        color = focusRingColor,
                                        topLeft = Offset(insetPx, insetPx),
                                        size = Size(rectW, rectH),
                                        cornerRadius = CornerRadius(ringRadius, ringRadius),
                                        style = ringStroke,
                                    )
                                }
                            }
                        }
                        .onKeyEvent { keyEvent ->
                            if (keyEvent.type == KeyEventType.KeyUp &&
                                (keyEvent.key == Key.DirectionCenter ||
                                    keyEvent.key == Key.Enter ||
                                    keyEvent.key == Key.NumPadEnter)
                            ) {
                                triggerSlotSelection(index)
                                true
                            } else {
                                false
                            }
                        }
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            selected = slotSelected
                            if (!slotDescription.isNullOrBlank()) {
                                contentDescription = slotDescription
                            }
                            onClick {
                                triggerSlotSelection(index)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // 将 proximity/beadFactor 读取下沉到独立子作用域，避免每帧动画触发整条轨道重组
                    DropletSlotContent(
                        index = index,
                        selected = slotSelected,
                        slotLeft = slotLeft,
                        slotRight = slotRight,
                        state = state,
                        itemContent = itemContent,
                    )
                }
            }
        }

        // Android 13+ 顶层零模糊液滴光学透镜 + 极清澈水滴高光细边：
        // 不在组合阶段读取 state.currentWidth，将动画几何读取完全下沉到布局/绘制阶段
        if (useDropletLens && state.initialized && trackSize.height > 0) {
            DropletBackdropLens(
                state = state,
                trackSize = trackSize,
                backdrop = dropletLensBackdrop,
            )
            LiquidDropletIndicator(
                state = state,
                emphasized = emphasized,
                overlayOnLens = true,
            )
        }
    }
}

@Composable
private fun DropletSlotContent(
    index: Int,
    selected: Boolean,
    slotLeft: Float,
    slotRight: Float,
    state: LiquidDropletState,
    itemContent: @Composable (index: Int, proximity: Float, swell: Float) -> Unit,
) {
    val proximity = if (state.initialized) {
        state.proximityForSlot(slotLeft, slotRight)
    } else if (selected) {
        1f
    } else {
        0f
    }
    val swell = if (proximity > 0.001f) state.beadFactor else 0f
    itemContent(index, proximity, swell)
}

@Composable
private fun DropletBackdropLens(
    state: LiquidDropletState,
    trackSize: IntSize,
    backdrop: Backdrop,
) {
    if (backdrop === emptyBackdrop()) return
    val density = LocalDensity.current.density
    val w = trackSize.width.toFloat()
    val h = trackSize.height.toFloat()

    Box(
        modifier = Modifier
            .layout { measurable, _ ->
                // 布局阶段读取液滴几何状态并上报整轨宽高，用物理坐标 place() 落位，兼顾零帧重组与 RTL 精确对齐
                val widthPx = state.currentWidth
                if (!state.initialized || h <= 0f || widthPx <= 2f) {
                    return@layout layout(trackSize.width, trackSize.height) {}
                }
                val currentHeight = state.computeCurrentHeightPx(h)
                val halfWidth = widthPx * 0.5f

                val left = (state.currentCenterX - halfWidth).coerceAtLeast(density * 2.5f)
                val right = (state.currentCenterX + halfWidth).coerceAtMost(w - density * 2.5f)
                val top = (h - currentHeight) * 0.5f
                val bottom = top + currentHeight

                val pillW = (right - left).coerceAtLeast(2f).roundToInt()
                val pillH = (bottom - top).coerceAtLeast(2f).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(pillW, pillH))
                layout(trackSize.width, trackSize.height) {
                    placeable.place(left.roundToInt(), top.roundToInt())
                }
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = {
                    val bead = state.beadFactor
                    val pillW = state.currentWidth.coerceAtLeast(2f)
                    val pillH = state.computeCurrentHeightPx(h)
                    val restRadius = min(pillH * 0.5f, density * state.maxCornerRadiusDp)
                    val beadRadius = min(pillW, pillH) * 0.5f
                    val cornerRadiusPx = lerpFloat(restRadius, beadRadius, bead)
                    ContinuousRoundedCornerShape(cornerRadiusPx)
                },
                effects = {
                    // 按实时最短边按比例约束 AGSL 折射边宽与折射量，防止约 20-29dp 小圆珠触发超过半径的折射畸变
                    val bead = state.beadFactor
                    val minSide = min(size.width, size.height).coerceAtLeast(2f)
                    val restRefractionH = min(9f * density, minSide * 0.27f)
                    val beadRefractionH = min(9f * density, minSide * 0.38f)
                    val refractionH = lerpFloat(restRefractionH, beadRefractionH, bead)
                        .coerceAtMost(minSide * 0.42f)
                    val restAmount = 18f * density
                    val beadAmount = min(22f * density, minSide * 0.78f)
                    val refractionAmt = lerpFloat(restAmount, beadAmount, bead)
                    lens(
                        refractionHeight = refractionH,
                        refractionAmount = refractionAmt,
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                },
                highlight = null,
                shadow = null,
            )
    )
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float {
    return start + (end - start) * fraction
}

/**
 * 标准三次贝塞尔时间缓动求值器（牛顿迭代反解 `Bx(u) = x` 并返回 `By(u)`，支持 `y1 > 1` 的弹性过冲）。
 */
internal fun evaluateCubicBezierY(x: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
    val clampedX = x.coerceIn(0f, 1f)
    if (clampedX <= 0f) return 0f
    if (clampedX >= 1f) return 1f

    val cx = 3f * x1
    val bx = 3f * (x2 - x1) - cx
    val ax = 1f - cx - bx

    val cy = 3f * y1
    val by = 3f * (y2 - y1) - cy
    val ay = 1f - cy - by

    var u = clampedX
    for (i in 0 until 6) {
        val currentX = ((ax * u + bx) * u + cx) * u - clampedX
        if (abs(currentX) < 1e-5f) break
        val derivative = (3f * ax * u + 2f * bx) * u + cx
        if (abs(derivative) < 1e-5f) break
        u = (u - currentX / derivative).coerceIn(0f, 1f)
    }
    return ((ay * u + by) * u + cy) * u
}

/**
 * 6 段三次贝塞尔有机液滴轮廓（严格 G1 水平切线连续，消除聚珠成圆时 12/6 点钟方向尖刺）：
 * - 移除此前破坏切线连续性的顶/底 `topBottomArch` 竖向拱起，保证顶/底段与左右圆弧严格水平相切，并与 AGSL 透镜轮廓 1:1 对齐；
 * - 聚珠接近正圆（顶/底水平跨度 `flatSpan <= 0.5f`）时衰减尾部捏合并跳过零长度顶/底段，退化为严格光滑的 4 段圆弧正圆。
 */
private fun buildLiquidDropletPath(
    outPath: Path,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerRadius: Float,
    bead: Float,
    velocityBias: Float,
    density: Float,
) {
    outPath.reset()
    val width = (right - left).coerceAtLeast(2f)
    val height = (bottom - top).coerceAtLeast(2f)
    val midY = (top + bottom) * 0.5f
    val r = cornerRadius.coerceIn(1f, min(width, height) * 0.5f)

    val kappa = 0.5522848f
    val k = r * kappa

    val rawTopLeftX = left + r
    val rawTopRightX = right - r
    val flatSpan = (rawTopRightX - rawTopLeftX).coerceAtLeast(0f)
    val hasFlatSpan = flatSpan > 0.5f
    val topMidX = (rawTopLeftX + rawTopRightX) * 0.5f
    val topLeftX = if (hasFlatSpan) rawTopLeftX else topMidX
    val topRightX = if (hasFlatSpan) rawTopRightX else topMidX

    val absBias = abs(velocityBias).coerceIn(0f, 1f)
    val movingRight = velocityBias >= 0f
    // 平直段趋近 0（圆珠态）时同步衰减尾部捏合，避免 12/6 点钟方向跨零水平距离出现台阶折角
    val flatSpanFactor = if (hasFlatSpan) {
        (flatSpan / (height * 0.35f)).coerceIn(0f, 1f)
    } else {
        0f
    }
    val tailPinchY = height * 0.10f * absBias * bead * flatSpanFactor
    val frontBulgeX = min(width * 0.06f, density * 3.0f) * absBias * bead

    val leftApexX = if (movingRight) left else left - frontBulgeX
    val rightApexX = if (movingRight) right + frontBulgeX else right

    val leftTopY = top + if (movingRight) tailPinchY else 0f
    val leftBottomY = bottom - if (movingRight) tailPinchY else 0f
    val rightTopY = top + if (!movingRight) tailPinchY else 0f
    val rightBottomY = bottom - if (!movingRight) tailPinchY else 0f

    outPath.moveTo(topLeftX, leftTopY)

    // 顶部过渡段：控制点 y 与端点齐平，保证与左右圆弧严格 G1 水平相切
    if (hasFlatSpan) {
        outPath.cubicTo(
            lerpFloat(topLeftX, topMidX, 0.55f),
            leftTopY,
            lerpFloat(topRightX, topMidX, 0.55f),
            rightTopY,
            topRightX,
            rightTopY,
        )
    }

    outPath.cubicTo(
        topRightX + k,
        rightTopY,
        rightApexX,
        midY - (midY - rightTopY) * (1f - kappa),
        rightApexX,
        midY,
    )

    outPath.cubicTo(
        rightApexX,
        midY + (rightBottomY - midY) * (1f - kappa),
        topRightX + k,
        rightBottomY,
        topRightX,
        rightBottomY,
    )

    // 底部过渡段：控制点 y 与端点齐平，保证与左右圆弧严格 G1 水平相切
    if (hasFlatSpan) {
        outPath.cubicTo(
            lerpFloat(topRightX, topMidX, 0.55f),
            rightBottomY,
            lerpFloat(topLeftX, topMidX, 0.55f),
            leftBottomY,
            topLeftX,
            leftBottomY,
        )
    }

    outPath.cubicTo(
        topLeftX - k,
        leftBottomY,
        leftApexX,
        midY + (leftBottomY - midY) * (1f - kappa),
        leftApexX,
        midY,
    )

    outPath.cubicTo(
        leftApexX,
        midY - (midY - leftTopY) * (1f - kappa),
        topLeftX - k,
        leftTopY,
        topLeftX,
        leftTopY,
    )

    outPath.close()
}
