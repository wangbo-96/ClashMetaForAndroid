package com.github.kr328.clash.design.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.resolveThemedColor
import java.lang.ref.WeakReference
import kotlin.math.max
import kotlin.math.min

/**
 * 底部悬浮胶囊导航栏的 iOS 26 液态玻璃实时动态模糊视图：
 * - 实时采样并虚化底栏正后方的全局背景层与滚动页面内容（卡片与文字滚过底栏下方时即时虚化折射）；
 * - 叠清透水晶内体、顶部液面弧形高光、内缘焦散微光与对角双面菲涅尔反光细边；
 * - Android 12+ 使用硬件加速 RenderNode + RenderEffect，Android 5-11 自动降级为 1/8 缩略轻量模糊。
 */
class LiveGlassBlurView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {
    private val density = resources.displayMetrics.density
    private val cornerRadiusPx = context.getPixels(R.dimen.main_floating_nav_radius).toFloat()
    private val outerRimWidthPx = density * 1.25f
    private val innerCausticWidthPx = density * 0.95f
    private val windowBackgroundColor = context.resolveThemedColor(android.R.attr.windowBackground)

    // Android 12+ 硬件加速模糊参数：四周外扩采样 16dp，让逼近底栏边缘的卡片色彩自然晕进液态玻璃
    private val hardwareBlurRadiusPx = density * 22f
    private val hardwareSamplePaddingPx = (density * 16f).toInt()
    private val softwareDownsample = 8

    private var backdropSourceRef: WeakReference<View>? = null
    private var contentSourceRef: WeakReference<View>? = null

    private var currentBackground: AppBackground = AppBackground.Default
    private var currentIsNight: Boolean = false

    private val selfLocation = IntArray(2)
    private val sourceLocation = IntArray(2)
    private val capsuleRect = RectF()
    private val domeRect = RectF()
    private val innerRimRect = RectF()
    private val outerRimRect = RectF()
    private val capsulePath = Path()
    private val destRect = Rect()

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

    // 防递归与静止零功耗保护：仅当窗口内其他视图触发绘制时再同步刷新一次底栏模糊
    private var isCapturing: Boolean = false
    private var selfInvalidated: Boolean = false

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        if (isCapturing || visibility != VISIBLE || width <= 0 || height <= 0) {
            return@OnPreDrawListener true
        }
        if (selfInvalidated) {
            selfInvalidated = false
            return@OnPreDrawListener true
        }
        selfInvalidated = true
        invalidate()
        true
    }

    init {
        refreshThemeStyle(UiStore(context))
    }

    /**
     * 绑定底栏后方的采样源视图（底层全局背景视图与主壳 ViewPager2，均不包含底栏自身，天然无递归风险）。
     */
    fun attachBlurSources(backdropView: View?, contentView: View) {
        backdropSourceRef = backdropView?.let { WeakReference(it) }
        contentSourceRef = WeakReference(contentView)
        requestBlurRefresh()
    }

    /**
     * 刷新液态玻璃叠层配色（浅色 / 暗黑 / 纯黑 AMOLED / 背景色温自动适配）并立即重绘。
     */
    fun refreshThemeStyle(uiStore: UiStore = UiStore(context)) {
        currentBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        currentIsNight = AppBackgroundManager.isNightTheme(context, uiStore)
        updateGlassShaders()
        requestBlurRefresh()
    }

    /**
     * 主动请求刷新一次底栏实时模糊。
     */
    fun requestBlurRefresh() {
        selfInvalidated = true
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDrawListener)
        requestBlurRefresh()
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        releaseBuffers()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val wf = w.toFloat()
        val hf = h.toFloat()
        capsuleRect.set(0f, 0f, wf, hf)

        val halfOuter = outerRimWidthPx * 0.5f
        outerRimRect.set(halfOuter, halfOuter, wf - halfOuter, hf - halfOuter)

        val innerInset = density * 1.6f
        innerRimRect.set(innerInset, innerInset, wf - innerInset, hf - innerInset)

        domeRect.set(density * 8f, density * 1.4f, wf - density * 8f, hf * 0.44f)
        destRect.set(0, 0, w, h)

        capsulePath.reset()
        capsulePath.addRoundRect(capsuleRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        updateGlassShaders()
        releaseSoftwareBitmaps()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0 || isCapturing) return

        canvas.save()
        canvas.clipPath(capsulePath)

        // 第一层：实时动态模糊底层背景与滚到底栏下面的页面卡片内容
        var blurDrawn = false
        val contentSource = contentSourceRef?.get()
        if (contentSource != null && contentSource.width > 0 && contentSource.height > 0) {
            isCapturing = true
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canvas.isHardwareAccelerated) {
                    blurDrawn = drawHardwareBlurredBackdrop(canvas, backdropSourceRef?.get(), contentSource)
                } else {
                    blurDrawn = drawSoftwareBlurredBackdrop(canvas, backdropSourceRef?.get(), contentSource)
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

        // 第二层：iOS 液态玻璃清透水晶内体 + 左上折射辉光 + 顶部液面高光
        canvas.drawRoundRect(capsuleRect, cornerRadiusPx, cornerRadiusPx, bodyPaint)
        canvas.drawRoundRect(capsuleRect, cornerRadiusPx, cornerRadiusPx, spotPaint)
        canvas.drawRoundRect(domeRect, cornerRadiusPx * 0.72f, cornerRadiusPx * 0.72f, domePaint)
        canvas.restore()

        // 第三层：内部焦散折射细光 + 外圈对角双面菲涅尔高光细边
        val innerRadius = (cornerRadiusPx - density * 1.6f).coerceAtLeast(2f)
        canvas.drawRoundRect(innerRimRect, innerRadius, innerRadius, innerCausticPaint)
        canvas.drawRoundRect(outerRimRect, cornerRadiusPx, cornerRadiusPx, outerRimPaint)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun drawHardwareBlurredBackdrop(
        canvas: Canvas,
        backdropSource: View?,
        contentSource: View,
    ): Boolean {
        val pad = hardwareSamplePaddingPx
        val captureWidth = width + pad * 2
        val captureHeight = height + pad * 2

        val node = (hardwareRenderNode as? RenderNode)
            ?: RenderNode("FloatingNavLiveBlur").also {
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

        getLocationInWindow(selfLocation)

        val recordingCanvas = node.beginRecording(captureWidth, captureHeight)
        try {
            recordingCanvas.drawColor(windowBackgroundColor)

            if (backdropSource != null && backdropSource.visibility == VISIBLE && backdropSource.width > 0) {
                drawSourceIntoCanvas(recordingCanvas, backdropSource, pad.toFloat(), 1f)
            }
            drawSourceIntoCanvas(recordingCanvas, contentSource, pad.toFloat(), 1f)
        } finally {
            node.endRecording()
        }

        canvas.save()
        canvas.translate(-pad.toFloat(), -pad.toFloat())
        canvas.drawRenderNode(node)
        canvas.restore()
        return true
    }

    private fun drawSoftwareBlurredBackdrop(
        canvas: Canvas,
        backdropSource: View?,
        contentSource: View,
    ): Boolean {
        val scaledW = (width / softwareDownsample).coerceAtLeast(16)
        val scaledH = (height / softwareDownsample).coerceAtLeast(12)

        var rawBmp = softwareRawBitmap
        if (rawBmp == null || rawBmp.isRecycled || rawBmp.width != scaledW || rawBmp.height != scaledH) {
            releaseSoftwareBitmaps()
            rawBmp = Bitmap.createBitmap(scaledW, scaledH, Bitmap.Config.ARGB_8888)
            softwareRawBitmap = rawBmp
            softwareRawCanvas = Canvas(rawBmp)
        }

        val rawCanvas = softwareRawCanvas ?: return false
        val scale = scaledW.toFloat() / width.toFloat()

        getLocationInWindow(selfLocation)
        rawCanvas.drawColor(windowBackgroundColor)
        if (backdropSource != null && backdropSource.visibility == VISIBLE && backdropSource.width > 0) {
            drawSourceIntoCanvas(rawCanvas, backdropSource, 0f, scale)
        }
        drawSourceIntoCanvas(rawCanvas, contentSource, 0f, scale)

        softwareBlurredBitmap?.let { old ->
            if (!old.isRecycled) old.recycle()
        }
        val blurred = AppBackgroundManager.stackBlur(rawBmp, radius = 4)
        softwareBlurredBitmap = blurred
        canvas.drawBitmap(blurred, null, destRect, bitmapPaint)
        return true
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
        if (source.scaleX != 1f || source.scaleY != 1f) {
            targetCanvas.scale(source.scaleX, source.scaleY)
        }
        source.draw(targetCanvas)
        targetCanvas.restore()
    }

    private fun updateGlassShaders() {
        if (width <= 0 || height <= 0) return

        val wf = width.toFloat()
        val hf = height.toFloat()

        // 复用全应用统一的 iOS 液态玻璃色板，并适当提高底栏通透度让实时模糊内容更晶莹剔透
        val effectiveBg = if (currentBackground.isCustomVisual) currentBackground else AppBackground.MintMist
        val palette = SoftGlassDrawable.resolveGlassPalette(effectiveBg, currentIsNight)

        val alphaScale = if (currentBackground == AppBackground.PureMinimal && currentIsNight) 0.78f else 0.76f
        val topColor = scaleAlpha(palette.fillTop, alphaScale)
        val midColor = scaleAlpha(palette.fillMid, alphaScale * 0.85f)
        val bottomColor = scaleAlpha(palette.fillBottom, alphaScale)

        bodyPaint.shader = LinearGradient(
            0f, 0f, 0f, hf,
            intArrayOf(topColor, midColor, bottomColor),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        spotPaint.shader = RadialGradient(
            wf * 0.22f,
            hf * 0.2f,
            max(wf * 0.5f, hf * 1.4f),
            palette.ambientSpot,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        domePaint.shader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            palette.domeGlossTop,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        innerCausticPaint.shader = LinearGradient(
            0f, 0f, wf, hf,
            intArrayOf(Color.TRANSPARENT, palette.causticMid, palette.causticBottom),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )

        outerRimPaint.shader = LinearGradient(
            0f, 0f, wf, hf,
            intArrayOf(palette.rimTop, palette.rimMid, palette.rimBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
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

    private fun releaseBuffers() {
        releaseSoftwareBitmaps()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (hardwareRenderNode as? RenderNode)?.discardDisplayList()
        }
        hardwareRenderNode = null
        hardwareEffectApplied = false
    }
}
