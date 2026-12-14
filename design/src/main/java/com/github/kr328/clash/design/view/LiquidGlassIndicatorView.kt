package com.github.kr328.clash.design.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.resolveThemedColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 仿 iPhone（iOS 26）贝塞尔液态玻璃选中透镜胶囊：
 * - 运动节奏全程采用三次贝塞尔缓动曲线（收拢聚珠 → 滚滑过去 → 贝塞尔过冲弹性摊开）；
 * - 液滴外形采用三次贝塞尔曲线（Path.cubicTo）实时绘制：静止为平滑胶囊，收拢时圆润鼓胀，
 *   滚滑时前端饱满、尾端随速度拉出细腻液滴拖尾，到达后柔和摊开；
 * - 按住横向拖动时聚拢为紧贴指尖滚动的小液珠，松手后沿贝塞尔曲线摊开落位。
 */
class LiquidGlassIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {
    private enum class MotionMode {
        Idle,
        RollingTransition,
        SpreadOnly,
        Dragging,
        Pressing,
    }

    private val density = resources.displayMetrics.density

    private var colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private var colorPrimaryContainer = context.resolveThemedColor(R.attr.colorClashPrimaryContainer)
    private var isNight = AppBackgroundManager.isNightTheme(context, UiStore(context))

    /**
     * 静止态上下预留内边距（dp），底部导航栏默认 6dp，首页模式条设为 5dp。
     */
    var restInsetVerticalDp: Float = 6f

    /**
     * 静止态最大圆角半径（dp），底部导航栏默认 20dp，首页模式条设为 13dp。
     */
    var maxCornerRadiusDp: Float = 20f

    /**
     * 强化着色液态玻璃态（例如首页服务运行中的模式胶囊：保留完整镜面高光与液态折射，同时呈饱满宝石质感）。
     */
    var emphasized: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    // 实时几何状态（中心坐标、当前宽度、液珠聚拢度 0=摊开 1=圆润小液珠、滚动相位与方向尾迹）
    private var initialized: Boolean = false
    private var currentCenterX: Float = 0f
    private var currentWidth: Float = 0f
    private var beadFactor: Float = 0f
    private var rollPhaseRad: Float = 0f
    private var smoothedVelocityX: Float = 0f

    // 动画起止参数
    private var motionMode: MotionMode = MotionMode.Idle
    private var animStartTimeMs: Long = 0L
    private var animDurationMs: Long = 450L
    private var lastFrameTimeMs: Long = 0L
    private var animStartCenterX: Float = 0f
    private var animStartWidth: Float = 0f
    private var animStartBeadFactor: Float = 0f
    private var targetCenterX: Float = 0f
    private var targetWidth: Float = 0f
    private var isAnimating: Boolean = false

    // 复用贝塞尔路径对象，避免 60/120Hz 动画期间产生额外内存分配
    private val dropletPath = Path()
    private val shadowPath = Path()
    private val innerRimPath = Path()
    private val outerRimPath = Path()
    private val domeRect = RectF()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tintGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val domeGlossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * 1.25f
    }
    private val innerCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * 1.0f
    }

    /**
     * 每帧位置或液珠状态变化时通知外部，用于同步刷新图标/文案高亮与微弹。
     */
    var onLiquidFrameUpdated: ((centerX: Float, swell: Float) -> Unit)? = null

    private val frameRunnable = object : Runnable {
        override fun run() {
            stepAnimation()
        }
    }

    /**
     * 刷新液态玻璃的主题色与日夜配色。
     */
    fun refreshStyle(uiStore: UiStore = UiStore(context)) {
        colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
        colorPrimaryContainer = context.resolveThemedColor(R.attr.colorClashPrimaryContainer)
        isNight = AppBackgroundManager.isNightTheme(context, uiStore)
        invalidate()
    }

    /**
     * 瞬间落位到指定槽位范围（用于初次布局与横竖屏尺寸校准）。
     */
    fun snapTo(left: Float, right: Float) {
        if (right <= left) return
        stopAnimation()
        val center = (left + right) * 0.5f
        val width = right - left
        currentCenterX = center
        currentWidth = width
        targetCenterX = center
        targetWidth = width
        beadFactor = 0f
        smoothedVelocityX = 0f
        motionMode = MotionMode.Idle
        initialized = true
        notifyFrameChanged()
        invalidate()
    }

    /**
     * 启动三段贝塞尔液态切换动画：缩成小液珠 → 贝塞尔滚滑 → 贝塞尔弹性摊开落位。
     */
    fun animateTo(left: Float, right: Float) {
        if (right <= left) return
        if (!initialized) {
            snapTo(left, right)
            return
        }

        val newCenter = (left + right) * 0.5f
        val newWidth = right - left
        val distance = abs(newCenter - currentCenterX)

        animStartTimeMs = SystemClock.uptimeMillis()
        animStartCenterX = currentCenterX
        animStartWidth = currentWidth
        animStartBeadFactor = beadFactor
        targetCenterX = newCenter
        targetWidth = newWidth

        if (distance < density * 8f) {
            motionMode = MotionMode.SpreadOnly
            animDurationMs = 250L
        } else {
            val slotsMoved = (distance / newWidth.coerceAtLeast(1f)).coerceIn(1f, 3f)
            motionMode = MotionMode.RollingTransition
            animDurationMs = (440L + ((slotsMoved - 1f) * 55f).toLong())
        }
        startAnimationIfNeeded()
    }

    /**
     * 按住横向拖动时聚拢为一颗紧贴指尖滚动的贝塞尔小液珠。
     */
    fun dragTo(centerX: Float, slotWidth: Float, minLeft: Float, maxRight: Float) {
        if (slotWidth <= 0f) return
        val beadW = computeBeadWidth(slotWidth)
        val half = beadW * 0.5f
        val clampedCenter = centerX.coerceIn(minLeft + half, (maxRight - half).coerceAtLeast(minLeft + half))

        targetCenterX = clampedCenter
        targetWidth = slotWidth
        motionMode = MotionMode.Dragging
        if (!initialized) {
            currentCenterX = clampedCenter
            currentWidth = beadW
            beadFactor = 1f
            initialized = true
        }
        startAnimationIfNeeded()
    }

    /**
     * 设置手指按压交互态：按下时微微向内聚拢蓄势，松开未切换时恢复摊开。
     */
    fun setPressing(pressing: Boolean) {
        if (!initialized) return
        if (pressing) {
            if (motionMode == MotionMode.Idle || motionMode == MotionMode.SpreadOnly) {
                motionMode = MotionMode.Pressing
                startAnimationIfNeeded()
            }
        } else if (motionMode == MotionMode.Pressing) {
            animateTo(targetCenterX - targetWidth * 0.5f, targetCenterX + targetWidth * 0.5f)
        }
    }

    private fun computeBeadWidth(slotWidth: Float): Float {
        val restHeight = (height - density * restInsetVerticalDp * 2f).coerceAtLeast(density * 30f)
        val idealBead = restHeight * 1.12f
        return idealBead.coerceIn(density * 34f, (slotWidth * 0.62f).coerceAtLeast(density * 34f))
    }

    private fun startAnimationIfNeeded() {
        if (isAnimating) return
        isAnimating = true
        lastFrameTimeMs = SystemClock.uptimeMillis()
        postOnAnimation(frameRunnable)
    }

    private fun stopAnimation() {
        isAnimating = false
        removeCallbacks(frameRunnable)
    }

    private fun stepAnimation() {
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameTimeMs).coerceIn(1L, 32L)) / 1000f
        lastFrameTimeMs = now

        val prevCenterX = currentCenterX
        var finished = false

        when (motionMode) {
            MotionMode.RollingTransition -> {
                val rawT = ((now - animStartTimeMs).toFloat() / animDurationMs.toFloat()).coerceIn(0f, 1f)
                val beadW = computeBeadWidth(targetWidth)
                val totalDelta = targetCenterX - animStartCenterX

                // 三段贝塞尔时间划分：0..shrinkEnd 缩珠，shrinkEnd..rollEnd 滚珠，rollEnd..1 过冲摊开
                val shrinkEnd = if (animStartBeadFactor > 0.7f) 0.08f else 0.25f
                val rollEnd = 0.72f

                if (rawT < shrinkEnd) {
                    // 第一段：快收三次贝塞尔曲线 (0.40, 0.00, 0.20, 1.00)，干脆利落地聚拢成小液珠
                    val u = rawT / shrinkEnd
                    val k = evaluateCubicBezierY(u, 0.40f, 0.00f, 0.20f, 1.00f)
                    currentWidth = lerp(animStartWidth, beadW, k)
                    currentCenterX = animStartCenterX + totalDelta * (0.06f * k * k)
                    beadFactor = lerp(animStartBeadFactor, 1f, k)
                } else if (rawT < rollEnd) {
                    // 第二段：顺滑滚珠三次贝塞尔曲线 (0.36, 0.00, 0.22, 1.00)，模拟水珠先加速滚动再柔和减速
                    val u = (rawT - shrinkEnd) / (rollEnd - shrinkEnd)
                    val k = evaluateCubicBezierY(u, 0.36f, 0.00f, 0.22f, 1.00f)
                    currentCenterX = lerp(animStartCenterX + totalDelta * 0.06f, targetCenterX, k)
                    // 滚动中段轻微拉长 10%，配合贝塞尔轮廓尾迹形成流动液珠感
                    val stretch = 1f + 0.10f * sin(u * PI).toFloat()
                    currentWidth = beadW * stretch
                    beadFactor = 1f
                } else {
                    // 第三段：弹性过冲三次贝塞尔曲线 (0.22, 1.28, 0.36, 1.00)，液珠顺滑摊开并带轻盈果冻回弹
                    val u = ((rawT - rollEnd) / (1f - rollEnd)).coerceIn(0f, 1f)
                    val spread = evaluateCubicBezierY(u, 0.22f, 1.28f, 0.36f, 1.00f)
                    val relax = evaluateCubicBezierY(u, 0.25f, 0.10f, 0.25f, 1.00f)
                    currentCenterX = targetCenterX
                    currentWidth = lerp(beadW, targetWidth, spread).coerceAtLeast(beadW * 0.9f)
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
                val rawT = ((now - animStartTimeMs).toFloat() / animDurationMs.toFloat()).coerceIn(0f, 1f)
                val spread = evaluateCubicBezierY(rawT, 0.22f, 1.24f, 0.36f, 1.00f)
                val relax = evaluateCubicBezierY(rawT, 0.25f, 0.10f, 0.25f, 1.00f)
                currentCenterX = lerp(animStartCenterX, targetCenterX, relax)
                currentWidth = lerp(animStartWidth, targetWidth, spread)
                beadFactor = lerp(animStartBeadFactor, 0f, relax)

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
                val beadW = computeBeadWidth(targetWidth) * 1.06f
                val followLerp = (dt * 24f).coerceAtMost(1f)
                val shapeLerp = (dt * 18f).coerceAtMost(1f)
                currentCenterX += (targetCenterX - currentCenterX) * followLerp
                currentWidth += (beadW - currentWidth) * shapeLerp
                beadFactor += (1f - beadFactor) * shapeLerp
            }
            MotionMode.Pressing -> {
                val pressedWidth = targetWidth * 0.88f
                val lerpStep = (dt * 18f).coerceAtMost(1f)
                currentWidth += (pressedWidth - currentWidth) * lerpStep
                beadFactor += (0.38f - beadFactor) * lerpStep
                if (abs(pressedWidth - currentWidth) < 0.4f && abs(0.38f - beadFactor) < 0.01f) {
                    finished = true
                }
            }
            MotionMode.Idle -> {
                finished = true
            }
        }

        // 平滑估算水平速度与滚转角，用于驱动贝塞尔液滴拖尾形变与镜面高光流转
        val deltaX = currentCenterX - prevCenterX
        val instantVelocityX = deltaX / dt.coerceAtLeast(0.001f)
        smoothedVelocityX += (instantVelocityX - smoothedVelocityX) * (dt * 18f).coerceAtMost(1f)

        val beadRadius = (computeBeadWidth(targetWidth) * 0.5f).coerceAtLeast(10f)
        rollPhaseRad = (rollPhaseRad + deltaX / beadRadius) % (2f * PI.toFloat())

        notifyFrameChanged()
        invalidate()

        if (finished) {
            isAnimating = false
        } else {
            postOnAnimation(frameRunnable)
        }
    }

    private fun notifyFrameChanged() {
        if (!initialized) return
        onLiquidFrameUpdated?.invoke(currentCenterX, beadFactor)
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float {
        return start + (end - start) * fraction
    }

    /**
     * 标准三次贝塞尔时间缓动求值器（P0=(0,0), P1=(x1,y1), P2=(x2,y2), P3=(1,1)）。
     * 通过牛顿迭代快速反解参数 u 使得 Bx(u) = x，再返回 By(u)，支持 y1 > 1 的弹性过冲曲线。
     */
    private fun evaluateCubicBezierY(x: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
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
     * 使用三次贝塞尔曲线（Path.cubicTo）构建液态水滴有机轮廓：
     * - 静止时为柔和超椭圆胶囊；
     * - 聚成液珠时上下边缘由贝塞尔控制点自然拱起成饱满水滴；
     * - 滚动时依据运动速度向行进反方向拉出细腻的尾端收尖，前端更圆润饱满。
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
    ) {
        outPath.reset()
        val width = (right - left).coerceAtLeast(2f)
        val height = (bottom - top).coerceAtLeast(2f)
        val midY = (top + bottom) * 0.5f
        val r = cornerRadius.coerceIn(1f, min(width, height) * 0.5f)

        // 标准四分之一圆弧的三次贝塞尔拟合常数 kappa ≈ 0.55228
        val kappa = 0.5522848f
        val k = r * kappa

        // 滚滑速度产生的液滴前后非对称张力：前端微微鼓圆，尾端微微拉尖收束
        val absBias = abs(velocityBias).coerceIn(0f, 1f)
        val movingRight = velocityBias >= 0f
        val tailPinchY = height * 0.10f * absBias * bead
        val frontBulgeX = min(width * 0.06f, density * 3.0f) * absBias * bead
        val topBottomArch = height * 0.055f * bead

        val leftApexX = if (movingRight) left else left - frontBulgeX
        val rightApexX = if (movingRight) right + frontBulgeX else right

        // 尾端上下肩点略微向中线收束，形成真实水珠滚动时的流体泪滴轮廓
        val leftTopY = top + if (movingRight) tailPinchY else 0f
        val leftBottomY = bottom - if (movingRight) tailPinchY else 0f
        val rightTopY = top + if (!movingRight) tailPinchY else 0f
        val rightBottomY = bottom - if (!movingRight) tailPinchY else 0f

        val topLeftX = left + r
        val topRightX = right - r
        val topMidX = (topLeftX + topRightX) * 0.5f

        // 起点：上边左圆角终点
        outPath.moveTo(topLeftX, leftTopY)

        // 上缘有机贝塞尔弧（聚成小液珠时微微向上拱起体现表面张力）
        outPath.cubicTo(
            lerp(topLeftX, topMidX, 0.55f),
            leftTopY - topBottomArch,
            lerp(topRightX, topMidX, 0.55f),
            rightTopY - topBottomArch,
            topRightX,
            rightTopY
        )

        // 右上角贝塞尔弧 -> 右侧中点
        outPath.cubicTo(
            topRightX + k,
            rightTopY,
            rightApexX,
            midY - (midY - rightTopY) * (1f - kappa),
            rightApexX,
            midY
        )

        // 右侧中点 -> 右下角贝塞尔弧
        outPath.cubicTo(
            rightApexX,
            midY + (rightBottomY - midY) * (1f - kappa),
            topRightX + k,
            rightBottomY,
            topRightX,
            rightBottomY
        )

        // 下缘有机贝塞尔弧（聚成小液珠时微微向下鼓圆）
        outPath.cubicTo(
            lerp(topRightX, topMidX, 0.55f),
            rightBottomY + topBottomArch,
            lerp(topLeftX, topMidX, 0.55f),
            leftBottomY + topBottomArch,
            topLeftX,
            leftBottomY
        )

        // 左下角贝塞尔弧 -> 左侧中点
        outPath.cubicTo(
            topLeftX - k,
            leftBottomY,
            leftApexX,
            midY + (leftBottomY - midY) * (1f - kappa),
            leftApexX,
            midY
        )

        // 左侧中点 -> 左上角贝塞尔弧闭合
        outPath.cubicTo(
            leftApexX,
            midY - (midY - leftTopY) * (1f - kappa),
            topLeftX - k,
            leftTopY,
            topLeftX,
            leftTopY
        )

        outPath.close()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!initialized || height <= 0 || currentWidth <= 1f) return

        val h = height.toFloat()
        val restInsetVertical = density * restInsetVerticalDp
        val extraVertical = density * 2.6f * beadFactor

        val halfWidth = currentWidth * 0.5f
        val left = (currentCenterX - halfWidth).coerceAtLeast(density * 2.5f)
        val right = (currentCenterX + halfWidth).coerceAtMost(width - density * 2.5f)
        val top = (restInsetVertical - extraVertical).coerceAtLeast(density * 2.0f)
        val bottom = (h - restInsetVertical + extraVertical).coerceAtMost(h - density * 2.0f)

        val pillWidth = (right - left).coerceAtLeast(2f)
        val pillHeight = (bottom - top).coerceAtLeast(2f)

        val restRadius = min(pillHeight * 0.5f, density * maxCornerRadiusDp)
        val beadRadius = min(pillWidth, pillHeight) * 0.5f
        val radius = lerp(restRadius, beadRadius, beadFactor)

        // 归一化速度偏移 [-1, 1]，控制贝塞尔水滴的前饱满/后拖尾有机形变
        val velocityBias = (smoothedVelocityX / (density * 1100f)).coerceIn(-1f, 1f)

        // 1. 贝塞尔柔光底影
        val shadowOffsetY = density * (2.0f + 1.8f * beadFactor)
        buildLiquidDropletPath(
            outPath = shadowPath,
            left = left + density * 1.2f,
            top = top + shadowOffsetY,
            right = right - density * 1.2f,
            bottom = bottom + shadowOffsetY,
            cornerRadius = radius,
            bead = beadFactor,
            velocityBias = velocityBias,
        )
        shadowPaint.color = if (isNight) {
            Color.argb((72 + 34 * beadFactor).toInt(), 0, 0, 0)
        } else {
            ColorUtils.setAlphaComponent(colorPrimary, (22 + 20 * beadFactor).toInt())
        }
        canvas.drawPath(shadowPath, shadowPaint)

        // 构建主贝塞尔液滴路径
        buildLiquidDropletPath(
            outPath = dropletPath,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            cornerRadius = radius,
            bead = beadFactor,
            velocityBias = velocityBias,
        )

        // 2. 通透液态玻璃内体
        val bodyTop: Int
        val bodyMid: Int
        val bodyBottom: Int
        if (emphasized) {
            bodyTop = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(colorPrimary, Color.WHITE, 0.24f),
                (224 + 22 * beadFactor).toInt().coerceAtMost(255)
            )
            bodyMid = ColorUtils.setAlphaComponent(colorPrimary, (204 + 26 * beadFactor).toInt().coerceAtMost(245))
            bodyBottom = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(colorPrimary, Color.BLACK, if (isNight) 0.16f else 0.08f),
                (226 + 20 * beadFactor).toInt().coerceAtMost(255)
            )
        } else if (isNight) {
            bodyTop = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(Color.WHITE, colorPrimary, 0.34f),
                (80 + 28 * beadFactor).toInt()
            )
            bodyMid = ColorUtils.setAlphaComponent(colorPrimary, (46 + 18 * beadFactor).toInt())
            bodyBottom = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(colorPrimaryContainer, colorPrimary, 0.48f),
                (86 + 28 * beadFactor).toInt()
            )
        } else {
            bodyTop = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(Color.WHITE, colorPrimaryContainer, 0.42f),
                (178 + 28 * beadFactor).toInt()
            )
            bodyMid = ColorUtils.setAlphaComponent(colorPrimaryContainer, (112 + 24 * beadFactor).toInt())
            bodyBottom = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(Color.WHITE, colorPrimary, 0.18f),
                (154 + 28 * beadFactor).toInt()
            )
        }
        bodyPaint.shader = LinearGradient(
            left, top, left, bottom,
            intArrayOf(bodyTop, bodyMid, bodyBottom),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(dropletPath, bodyPaint)

        // 3. 滚动液珠流转光斑 + 4. 顶部弧形液面镜面高光（严格裁剪在贝塞尔液滴内部）
        canvas.save()
        canvas.clipPath(dropletPath)

        val centerX = (left + right) * 0.5f
        val rollOffsetX = sin(rollPhaseRad) * (pillWidth * 0.18f * beadFactor) + velocityBias * pillWidth * 0.16f
        val rollOffsetY = (0.28f + 0.07f * cos(rollPhaseRad) * beadFactor) * pillHeight
        val glowRadius = max(pillWidth * 0.60f, pillHeight * 0.85f)
        tintGlowPaint.shader = RadialGradient(
            centerX + rollOffsetX,
            top + rollOffsetY,
            glowRadius,
            intArrayOf(
                Color.argb(if (isNight) (94 + 44 * beadFactor).toInt() else (206 + 38 * beadFactor).toInt(), 255, 255, 255),
                ColorUtils.setAlphaComponent(colorPrimary, if (isNight) 42 else 28),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.54f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(dropletPath, tintGlowPaint)

        val domeInsetX = min(density * 5f, pillWidth * 0.16f)
        val domeInsetY = density * 1.4f
        domeRect.set(
            left + domeInsetX,
            top + domeInsetY,
            right - domeInsetX,
            top + pillHeight * 0.46f
        )
        domeGlossPaint.shader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            Color.argb(if (isNight) (84 + 34 * beadFactor).toInt() else (216 + 32 * beadFactor).toInt(), 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(domeRect, radius * 0.7f, radius * 0.7f, domeGlossPaint)
        canvas.restore()

        // 5. 内部下缘主题色折射焦散光带（沿同步收缩的贝塞尔液滴路径绘制）
        val innerInset = density * 1.6f
        buildLiquidDropletPath(
            outPath = innerRimPath,
            left = left + innerInset,
            top = top + innerInset,
            right = right - innerInset,
            bottom = bottom - innerInset,
            cornerRadius = (radius - innerInset).coerceAtLeast(2f),
            bead = beadFactor,
            velocityBias = velocityBias,
        )
        innerCausticPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(
                Color.TRANSPARENT,
                ColorUtils.setAlphaComponent(colorPrimary, if (isNight) 96 else 72),
                Color.argb(if (isNight) 88 else 192, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(innerRimPath, innerCausticPaint)

        // 6. 外圈双面菲涅尔反光贝塞尔细边
        val halfStroke = outerRimPaint.strokeWidth * 0.5f
        buildLiquidDropletPath(
            outPath = outerRimPath,
            left = left + halfStroke,
            top = top + halfStroke,
            right = right - halfStroke,
            bottom = bottom - halfStroke,
            cornerRadius = (radius - halfStroke).coerceAtLeast(2f),
            bead = beadFactor,
            velocityBias = velocityBias,
        )
        outerRimPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(
                Color.argb(if (isNight) (168 + 48 * beadFactor).toInt() else 255, 255, 255, 255),
                ColorUtils.setAlphaComponent(colorPrimary, if (isNight) 74 else 52),
                Color.argb(if (isNight) (126 + 44 * beadFactor).toInt() else 242, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(outerRimPath, outerRimPaint)
    }
}
