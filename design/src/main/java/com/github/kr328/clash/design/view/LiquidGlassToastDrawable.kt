package com.github.kr328.clash.design.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.resolveThemedColor
import java.lang.ref.WeakReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 仿 iOS 26 三次贝塞尔液态玻璃悬浮 Toast 胶囊 Drawable：
 * 1. 外轮廓、内焦散边与外菲涅尔高光边全程采用三次贝塞尔曲线（Path.cubicTo）绘制，消除直线到圆弧的曲率折角；
 * 2. 支持“液滴聚珠 → 三次贝塞尔舒展摊开”的入场形变（伴随表面张力微拱与高光流转），与底部导航栏液态物理保持统一；
 * 3. 实时采样并模糊胶囊正后方的全局壁纸与页面内容（自动跳过 Toast 自身，彻底避免递归与重影）；
 * 4. Android 12+ 使用硬件 RenderNode + RenderEffect，Android 5-11 自动降级为轻量缩略 StackBlur。
 */
class LiquidGlassToastDrawable(
    private val hostView: View,
    backdropView: View?,
    contentContainer: ViewGroup?,
    private val background: AppBackground,
    private val isNight: Boolean,
) : Drawable() {

    private val context: Context = hostView.context
    private val density: Float = context.resources.displayMetrics.density
    private val outerRimWidthPx: Float = density * 1.2f
    private val innerCausticWidthPx: Float = density * 0.95f
    private val windowBackgroundColor: Int = context.resolveThemedColor(android.R.attr.windowBackground)

    // 实时模糊参数：Android 12+ 硬件模糊外扩 14dp 边缘采样，Android 5-11 使用 1/6 缩略软件模糊
    private val hardwareBlurRadiusPx: Float = density * 20f
    private val hardwareSamplePaddingPx: Int = (density * 14f).toInt()
    private val softwareDownsample: Int = 6

    private val backdropSourceRef: WeakReference<View>? = backdropView?.let { WeakReference(it) }
    private val contentContainerRef: WeakReference<ViewGroup>? = contentContainer?.let { WeakReference(it) }

    private val selfLocation = IntArray(2)
    private val sourceLocation = IntArray(2)

    // 复用路径与矩形对象，确保 60/120Hz 贝塞尔摊开动画期间零额外内存分配
    private val activeRect = RectF()
    private val domeRect = RectF()
    private val dropletPath = Path()
    private val innerRimPath = Path()
    private val outerRimPath = Path()
    private val domePath = Path()
    private val destRect = Rect()

    // 当前液态水滴摊开进度（0 = 圆润小液珠，1 = 完全舒展的连续贝塞尔玻璃胶囊）
    private var morphRawProgress: Float = 1f
    private var currentCornerRadiusPx: Float = density * 20f

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = innerCausticWidthPx
    }
    private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = outerRimWidthPx
    }

    // Android 12+ 硬件 RenderNode 缓存
    private var hardwareRenderNode: Any? = null
    private var hardwareEffectApplied: Boolean = false

    // Android 5-11 轻量软件模糊复用位图
    private var softwareRawBitmap: Bitmap? = null
    private var softwareRawCanvas: Canvas? = null
    private var softwareBlurredBitmap: Bitmap? = null

    private var isCapturing: Boolean = false

    /**
     * 当前贝塞尔液滴实时外接矩形（供 ViewOutlineProvider 同步驱动阴影随水滴摊开）。
     */
    val currentOutlineRect: RectF
        get() = activeRect

    /**
     * 当前贝塞尔液滴实时圆角半径。
     */
    val pillCornerRadiusPx: Float
        get() = currentCornerRadiusPx

    /**
     * 更新水滴摊开原始进度 [0f, 1f]，按三次贝塞尔时间曲线重建当前帧的液态路径与高光流转。
     */
    fun setMorphProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        if (abs(morphRawProgress - clamped) < 0.0005f && !bounds.isEmpty) return
        morphRawProgress = clamped
        if (!bounds.isEmpty) {
            rebuildBezierGeometry()
            invalidateSelf()
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        destRect.set(bounds.left, bounds.top, bounds.right, bounds.bottom)
        rebuildBezierGeometry()
        releaseSoftwareBitmaps()
    }

    /**
     * 根据当前进度通过三次贝塞尔时间函数计算水滴宽度、垂直表面张力微拱与三层贝塞尔轮廓路径。
     */
    private fun rebuildBezierGeometry() {
        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        val r = bounds.right.toFloat()
        val b = bounds.bottom.toFloat()
        val fullW = (r - l).coerceAtLeast(1f)
        val fullH = (b - t).coerceAtLeast(1f)
        val centerX = (l + r) * 0.5f
        val centerY = (t + b) * 0.5f

        // 宽度摊开采用“蓄势小水珠 → 疾速舒展 → 柔顺制动”的 S 型三次贝塞尔曲线，让水珠到胶囊的展开肉眼清晰可感
        val spreadEase = cubicBezier(morphRawProgress, 0.34f, 0.04f, 0.18f, 1.0f)
        // 液珠聚拢因子（1 = 圆润水珠，0 = 稳定胶囊）
        val beadFactor = (1f - cubicBezier(morphRawProgress, 0.38f, 0.0f, 0.24f, 1.0f)).coerceIn(0f, 1f)
        // 摊开中段的瞬时张力波峰，模拟液体舒展时的轻微收腰回弹感
        val stretchWave = sin(morphRawProgress * PI).toFloat() * (1f - morphRawProgress * 0.35f)

        val beadWidth = min(fullW, fullH * 1.08f)
        val curW = lerp(beadWidth, fullW, spreadEase).coerceIn(2f, fullW)
        // 保持在 bounds 垂直范围内：聚珠时圆润饱满，快速摊开中段略微收紧 1.8dp 模拟体积守恒
        val squeezeY = density * 1.8f * stretchWave
        val curH = (fullH - squeezeY * 2f).coerceAtLeast(fullH * 0.84f)

        val left = centerX - curW * 0.5f
        val right = centerX + curW * 0.5f
        val top = centerY - curH * 0.5f
        val bottom = centerY + curH * 0.5f

        activeRect.set(left, top, right, bottom)

        val restRadius = min(curH * 0.5f, density * 22f)
        val beadRadius = min(curW, curH) * 0.5f
        currentCornerRadiusPx = lerp(restRadius, beadRadius, beadFactor)

        // 表面张力上下弧面微拱：水珠与舒展过渡阶段柔和外鼓，落位后拉平为丝滑胶囊
        val surfaceBulge = density * (1.2f * beadFactor + 0.7f * stretchWave)

        buildBezierPillPath(
            outPath = dropletPath,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            cornerRadius = currentCornerRadiusPx,
            surfaceBulge = surfaceBulge,
        )

        val innerInset = density * 1.55f
        buildBezierPillPath(
            outPath = innerRimPath,
            left = left + innerInset,
            top = top + innerInset,
            right = right - innerInset,
            bottom = bottom - innerInset,
            cornerRadius = (currentCornerRadiusPx - innerInset).coerceAtLeast(2f),
            surfaceBulge = surfaceBulge * 0.85f,
        )

        val halfOuter = outerRimWidthPx * 0.5f
        buildBezierPillPath(
            outPath = outerRimPath,
            left = left + halfOuter,
            top = top + halfOuter,
            right = right - halfOuter,
            bottom = bottom - halfOuter,
            cornerRadius = (currentCornerRadiusPx - halfOuter).coerceAtLeast(2f),
            surfaceBulge = surfaceBulge,
        )

        val domeInsetX = min(density * 10f, curW * 0.14f)
        domeRect.set(left + domeInsetX, top + density * 1.2f, right - domeInsetX, top + curH * 0.46f)
        buildBezierPillPath(
            outPath = domePath,
            left = domeRect.left,
            top = domeRect.top,
            right = domeRect.right,
            bottom = domeRect.bottom,
            cornerRadius = (domeRect.height() * 0.5f).coerceAtLeast(2f),
            surfaceBulge = surfaceBulge * 0.4f,
        )

        updateGlassShaders(left, top, right, bottom, curW, curH, beadFactor, stretchWave)
    }

    private fun updateGlassShaders(
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        w: Float,
        h: Float,
        beadFactor: Float,
        stretchWave: Float,
    ) {
        // 默认背景下也统一采用清透薄荷液态玻璃色板，与底部悬浮导航栏完全一致
        val effectiveBg = if (background.isCustomVisual) background else AppBackground.MintMist
        val palette = SoftGlassDrawable.resolveGlassPalette(effectiveBg, isNight)

        val alphaScale = if (background == AppBackground.PureMinimal && isNight) 0.86f else 0.82f
        val fillTop = scaleAlpha(palette.fillTop, alphaScale)
        val fillMid = scaleAlpha(palette.fillMid, alphaScale * 0.90f)
        val fillBottom = scaleAlpha(palette.fillBottom, alphaScale)

        bodyPaint.shader = LinearGradient(
            l, t, l, b,
            intArrayOf(fillTop, fillMid, fillBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        // 随着水滴舒展，内部折射高光斑由正中心柔和滑向左上角，增强液体流动光感
        val spotCenterX = l + w * lerp(0.50f, 0.24f, 1f - beadFactor)
        val spotCenterY = t + h * (0.22f + 0.08f * beadFactor)
        spotPaint.shader = RadialGradient(
            spotCenterX,
            spotCenterY,
            max(w * 0.52f, h * 1.35f),
            scaleAlpha(palette.ambientSpot, 1f + 0.18f * stretchWave),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        domePaint.shader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            scaleAlpha(palette.domeGlossTop, 1f + 0.12f * beadFactor),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        innerCausticPaint.shader = LinearGradient(
            l, t, r, b,
            intArrayOf(Color.TRANSPARENT, palette.causticMid, palette.causticBottom),
            floatArrayOf(0f, 0.60f, 1f),
            Shader.TileMode.CLAMP
        )

        outerRimPaint.shader = LinearGradient(
            l, t, r, b,
            intArrayOf(palette.rimTop, palette.rimMid, palette.rimBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty || isCapturing) return

        val width = bounds.width()
        val height = bounds.height()
        if (width <= 0 || height <= 0) return

        canvas.save()
        canvas.clipPath(dropletPath)

        // 第一层：实时模糊胶囊背后的全局壁纸与页面内容（裁剪在动态三次贝塞尔液滴路径内部）
        var blurDrawn = false
        val backdrop = backdropSourceRef?.get()
        val contentGroup = contentContainerRef?.get()
        if (backdrop != null || contentGroup != null) {
            isCapturing = true
            try {
                blurDrawn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canvas.isHardwareAccelerated) {
                    drawHardwareBlurredBackdrop(canvas, width, height, backdrop, contentGroup)
                } else {
                    drawSoftwareBlurredBackdrop(canvas, width, height, backdrop, contentGroup)
                }
            } catch (_: Throwable) {
                blurDrawn = false
            } finally {
                isCapturing = false
            }
        }

        if (!blurDrawn) {
            canvas.drawColor(windowBackgroundColor)
        }

        // 第二层：清透水晶玻璃内体 + 流转折射光斑 + 顶部贝塞尔弧面高光
        canvas.drawPath(dropletPath, bodyPaint)
        canvas.drawPath(dropletPath, spotPaint)
        canvas.drawPath(domePath, domePaint)
        canvas.restore()

        // 第三层：沿连续三次贝塞尔轮廓绘制内焦散光带与外菲涅尔高光细边
        canvas.drawPath(innerRimPath, innerCausticPaint)
        canvas.drawPath(outerRimPath, outerRimPaint)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun drawHardwareBlurredBackdrop(
        canvas: Canvas,
        width: Int,
        height: Int,
        backdrop: View?,
        contentGroup: ViewGroup?,
    ): Boolean {
        val pad = hardwareSamplePaddingPx
        val captureWidth = width + pad * 2
        val captureHeight = height + pad * 2

        val node = (hardwareRenderNode as? RenderNode)
            ?: RenderNode("LiquidGlassToastBlur").also {
                hardwareRenderNode = it
                hardwareEffectApplied = false
            }

        node.setPosition(0, 0, captureWidth, captureHeight)
        if (!hardwareEffectApplied) {
            node.setRenderEffect(
                RenderEffect.createBlurEffect(
                    hardwareBlurRadiusPx,
                    hardwareBlurRadiusPx,
                    Shader.TileMode.CLAMP
                )
            )
            hardwareEffectApplied = true
        }

        hostView.getLocationInWindow(selfLocation)

        val recordingCanvas = node.beginRecording(captureWidth, captureHeight)
        try {
            recordingCanvas.drawColor(windowBackgroundColor)
            drawBehindViews(recordingCanvas, backdrop, contentGroup, pad.toFloat(), 1f)
        } finally {
            node.endRecording()
        }

        canvas.save()
        canvas.translate(bounds.left - pad.toFloat(), bounds.top - pad.toFloat())
        canvas.drawRenderNode(node)
        canvas.restore()
        return true
    }

    private fun drawSoftwareBlurredBackdrop(
        canvas: Canvas,
        width: Int,
        height: Int,
        backdrop: View?,
        contentGroup: ViewGroup?,
    ): Boolean {
        val scaledW = (width / softwareDownsample).coerceAtLeast(16)
        val scaledH = (height / softwareDownsample).coerceAtLeast(10)

        var rawBmp = softwareRawBitmap
        if (rawBmp == null || rawBmp.isRecycled || rawBmp.width != scaledW || rawBmp.height != scaledH) {
            releaseSoftwareBitmaps()
            rawBmp = Bitmap.createBitmap(scaledW, scaledH, Bitmap.Config.ARGB_8888)
            softwareRawBitmap = rawBmp
            softwareRawCanvas = Canvas(rawBmp)
        }

        val rawCanvas = softwareRawCanvas ?: return false
        val scale = scaledW.toFloat() / width.toFloat()

        hostView.getLocationInWindow(selfLocation)
        rawCanvas.drawColor(windowBackgroundColor)
        drawBehindViews(rawCanvas, backdrop, contentGroup, 0f, scale)

        softwareBlurredBitmap?.let { old ->
            if (!old.isRecycled) old.recycle()
        }
        val blurred = AppBackgroundManager.stackBlur(rawBmp, radius = 4)
        softwareBlurredBitmap = blurred
        canvas.drawBitmap(blurred, null, destRect, bitmapPaint)
        return true
    }

    /**
     * 绘制位于 Toast 正后方的全局背景与页面同级子视图，自动跳过 Toast 自身分支避免自绘重影。
     */
    private fun drawBehindViews(
        targetCanvas: Canvas,
        backdrop: View?,
        contentGroup: ViewGroup?,
        paddingPx: Float,
        scale: Float,
    ) {
        if (backdrop != null && backdrop.visibility == View.VISIBLE && backdrop.width > 0) {
            drawSourceIntoCanvas(targetCanvas, backdrop, paddingPx, scale)
        }

        if (contentGroup == null) return
        for (index in 0 until contentGroup.childCount) {
            val child = contentGroup.getChildAt(index)
            if (child.visibility != View.VISIBLE || child.width <= 0 || child.height <= 0) continue
            if (containsHost(child)) continue
            drawSourceIntoCanvas(targetCanvas, child, paddingPx, scale)
        }
    }

    /**
     * 判断候选子视图是否就是 Toast 自身或包裹 Toast 的分支，确保采样底层内容时不把 Toast 画进去。
     */
    private fun containsHost(candidate: View): Boolean {
        if (candidate === hostView) return true
        var parent = hostView.parent
        while (parent is View) {
            if (parent === candidate) return true
            parent = parent.parent
        }
        return false
    }

    private fun drawSourceIntoCanvas(
        targetCanvas: Canvas,
        source: View,
        paddingPx: Float,
        scale: Float,
    ) {
        source.getLocationInWindow(sourceLocation)
        val offsetX = (selfLocation[0] - sourceLocation[0]).toFloat()
        val offsetY = (selfLocation[1] - sourceLocation[1]).toFloat()

        targetCanvas.save()
        if (scale != 1f) {
            targetCanvas.scale(scale, scale)
        }
        targetCanvas.translate(paddingPx - offsetX, paddingPx - offsetY)
        source.draw(targetCanvas)
        targetCanvas.restore()
    }

    private fun scaleAlpha(color: Int, factor: Float): Int {
        val newAlpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(newAlpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun releaseSoftwareBitmaps() {
        softwareRawBitmap?.let { if (!it.isRecycled) it.recycle() }
        softwareRawBitmap = null
        softwareRawCanvas = null
        softwareBlurredBitmap?.let { if (!it.isRecycled) it.recycle() }
        softwareBlurredBitmap = null
    }

    /**
     * Toast 退场销毁时释放临时模糊缓存与 RenderNode，避免长期驻留内存。
     */
    fun release() {
        releaseSoftwareBitmaps()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (hardwareRenderNode as? RenderNode)?.discardDisplayList()
        }
        hardwareRenderNode = null
        hardwareEffectApplied = false
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        spotPaint.alpha = alpha
        domePaint.alpha = alpha
        innerCausticPaint.alpha = alpha
        outerRimPaint.alpha = alpha
        bitmapPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        bitmapPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    /**
     * Toast 左侧发光玻璃珠状态指示点（柔和外光晕 + 饱满主题色晶珠 + 左上微高光）。
     */
    class LuminousDotDrawable(
        private val dotColor: Int,
        private val sizePx: Int,
    ) : Drawable() {
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(190, 255, 255, 255)
        }

        init {
            setBounds(0, 0, sizePx, sizePx)
        }

        override fun getIntrinsicWidth(): Int = sizePx

        override fun getIntrinsicHeight(): Int = sizePx

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val outerR = min(bounds.width(), bounds.height()) * 0.5f
            val coreR = outerR * 0.66f

            haloPaint.shader = RadialGradient(
                cx, cy, outerR.coerceAtLeast(1f),
                ColorUtils.setAlphaComponent(dotColor, 108),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            corePaint.shader = RadialGradient(
                cx - coreR * 0.25f,
                cy - coreR * 0.25f,
                (coreR * 1.3f).coerceAtLeast(1f),
                ColorUtils.blendARGB(dotColor, Color.WHITE, 0.34f),
                dotColor,
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val outerR = min(bounds.width(), bounds.height()) * 0.5f
            val coreR = outerR * 0.66f

            canvas.drawCircle(cx, cy, outerR, haloPaint)
            canvas.drawCircle(cx, cy, coreR, corePaint)
            canvas.drawCircle(cx - coreR * 0.28f, cy - coreR * 0.28f, coreR * 0.26f, glossPaint)
        }

        override fun setAlpha(alpha: Int) {
            haloPaint.alpha = alpha
            corePaint.alpha = alpha
            glossPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            corePaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        // 标准四分之一圆弧的三次贝塞尔切线系数（4/3 * tan(π/8) ≈ 0.5522848）
        private const val BEZIER_CIRCLE_K = 0.5522848f

        private fun lerp(start: Float, end: Float, t: Float): Float = start + (end - start) * t

        /**
         * 标准三次贝塞尔时间曲线求解（牛顿迭代求参数 u，使 B_x(u) = x 并返回 B_y(u)）。
         */
        private fun cubicBezier(x: Float, p1x: Float, p1y: Float, p2x: Float, p2y: Float): Float {
            val clampedX = x.coerceIn(0f, 1f)
            if (clampedX <= 0f) return 0f
            if (clampedX >= 1f) return 1f

            var u = clampedX
            repeat(5) {
                val inv = 1f - u
                val bx = 3f * inv * inv * u * p1x + 3f * inv * u * u * p2x + u * u * u
                val dbx = 3f * inv * inv * p1x + 6f * inv * u * (p2x - p1x) + 3f * u * u * (1f - p2x)
                if (abs(dbx) < 1e-5f) return@repeat
                u = (u - (bx - clampedX) / dbx).coerceIn(0f, 1f)
            }
            val inv = 1f - u
            return 3f * inv * inv * u * p1y + 3f * inv * u * u * p2y + u * u * u
        }

        /**
         * 全程使用 Path.cubicTo 构建连续平滑的液态玻璃胶囊轮廓：
         * - 四角采用连续切入的三次贝塞尔超椭圆圆角（消除直线与圆弧的硬拐点）；
         * - 顶边与底边按 surfaceBulge 引入柔和三次贝塞尔弧面张力，使水滴舒展过程具备有机液体弹性。
         */
        private fun buildBezierPillPath(
            outPath: Path,
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            cornerRadius: Float,
            surfaceBulge: Float,
        ) {
            outPath.reset()
            val w = (right - left).coerceAtLeast(2f)
            val h = (bottom - top).coerceAtLeast(2f)
            val maxR = min(w, h) * 0.5f
            val r = cornerRadius.coerceIn(1f, maxR)

            // 连续曲率切入长度（略宽于标准圆角半径），让长直边过渡到圆角丝滑无接缝
            val leadX = (r * 1.12f).coerceAtMost(w * 0.5f)
            val leadY = (r * 1.06f).coerceAtMost(h * 0.5f)
            val ctrlX = leadX * BEZIER_CIRCLE_K
            val ctrlY = leadY * BEZIER_CIRCLE_K

            val topSpan = (right - leadX) - (left + leadX)
            val midSpanCtrl = topSpan * 0.34f
            val clampedBulge = surfaceBulge.coerceAtMost(h * 0.14f)

            // 起点：左上切入点
            outPath.moveTo(left + leadX, top)

            // 1. 顶边三次贝塞尔（带液体表面张力微拱）
            outPath.cubicTo(
                left + leadX + midSpanCtrl, top - clampedBulge,
                right - leadX - midSpanCtrl, top - clampedBulge,
                right - leadX, top
            )

            // 2. 右上连续圆角（三次贝塞尔）
            outPath.cubicTo(
                right - leadX + ctrlX, top,
                right, top + leadY - ctrlY,
                right, top + leadY
            )

            // 3. 右侧边缘
            if (bottom - leadY > top + leadY + 0.5f) {
                outPath.lineTo(right, bottom - leadY)
            }

            // 4. 右下连续圆角（三次贝塞尔）
            outPath.cubicTo(
                right, bottom - leadY + ctrlY,
                right - leadX + ctrlX, bottom,
                right - leadX, bottom
            )

            // 5. 底边三次贝塞尔（对称表面张力微拱）
            outPath.cubicTo(
                right - leadX - midSpanCtrl, bottom + clampedBulge,
                left + leadX + midSpanCtrl, bottom + clampedBulge,
                left + leadX, bottom
            )

            // 6. 左下连续圆角（三次贝塞尔）
            outPath.cubicTo(
                left + leadX - ctrlX, bottom,
                left, bottom - leadY + ctrlY,
                left, bottom - leadY
            )

            // 7. 左侧边缘
            if (bottom - leadY > top + leadY + 0.5f) {
                outPath.lineTo(left, top + leadY)
            }

            // 8. 左上连续圆角（三次贝塞尔闭合）
            outPath.cubicTo(
                left, top + leadY - ctrlY,
                left + leadX - ctrlX, top,
                left + leadX, top
            )

            outPath.close()
        }
    }
}
