package com.github.kr328.clash.design.component

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.common.compat.getDrawableCompat
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.view.SoftGlassDrawable
import kotlin.math.max
import kotlin.math.min

/**
 * 代理节点自定义卡片视图：
 * 默认背景呈现极简描边卡片；自定义背景模式下呈现 iOS 液态玻璃卡片（选中节点呈宝石透光液态玻璃）。
 */
class ProxyView(
    context: Context,
    config: ProxyViewConfig,
) : View(context) {

    init {
        background = context.getDrawableCompat(config.clickableBackground)
    }

    var state: ProxyViewState? = null
    constructor(context: Context) : this(context, ProxyViewConfig(context, 2))

    private val density = resources.displayMetrics.density
    private val windowLocation = IntArray(2)
    private val backdropMatrix = Matrix()
    private val backdropBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val domeRect = RectF()
    private val innerRimRect = RectF()
    private val outerRimRect = RectF()

    // 复用 Shader 缓存，避免节点列表高速滚动时产生额外对象分配
    private var cachedShaderWidth: Float = -1f
    private var cachedShaderHeight: Float = -1f
    private var cachedShaderBackground: AppBackground? = null
    private var cachedShaderNight: Boolean = false
    private var cachedGlassFillShader: LinearGradient? = null
    private var cachedGlassDomeShader: LinearGradient? = null
    private var cachedGlassCausticShader: LinearGradient? = null
    private var cachedGlassRimShader: LinearGradient? = null
    private var cachedSelectedDomeShader: LinearGradient? = null
    private var cachedSelectedRimShader: LinearGradient? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val state = state ?: return super.onMeasure(widthMeasureSpec, heightMeasureSpec)

        val width = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.UNSPECIFIED ->
                resources.displayMetrics.widthPixels
            MeasureSpec.AT_MOST, MeasureSpec.EXACTLY ->
                MeasureSpec.getSize(widthMeasureSpec)
            else ->
                throw IllegalArgumentException("invalid measure spec")
        }

        state.paint.apply {
            reset()

            textSize = state.config.textSize

            getTextBounds("Stub!", 0, 1, state.rect)
        }

        val textHeight = state.rect.height()
        val exceptHeight = (state.config.layoutPadding * 2 +
                state.config.contentPadding * 2 +
                textHeight * 2 +
                state.config.textMargin).toInt()

        val height = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.UNSPECIFIED ->
                exceptHeight
            MeasureSpec.AT_MOST, MeasureSpec.EXACTLY ->
                exceptHeight.coerceAtMost(MeasureSpec.getSize(heightMeasureSpec))
            else ->
                throw IllegalArgumentException("invalid measure spec")
        }

        setMeasuredDimension(width, height)
    }

    override fun draw(canvas: Canvas) {
        val state = state ?: return super.draw(canvas)

        if (state.update(false))
            postInvalidate()

        val width = width.toFloat()
        val height = height.toFloat()

        val paint = state.paint

        paint.reset()
        paint.isAntiAlias = true
        paint.color = state.background
        paint.style = Paint.Style.FILL

        // 绘制卡片背景与描边（自定义背景模式下升级为 iOS 液态玻璃与宝石着色液态玻璃）
        canvas.apply {
            if (state.config.proxyLine == 1) {
                drawRect(0f, 0f, width, height, paint)
            } else {
                val pad = state.config.layoutPadding
                val radius = state.config.cardRadius
                val path = state.path

                path.reset()
                path.addRoundRect(
                    pad,
                    pad,
                    width - pad,
                    height - pad,
                    radius,
                    radius,
                    Path.Direction.CW,
                )

                val isLiquidMode = state.config.background.isCustomVisual
                if (isLiquidMode) {
                    ensureGlassShaders(state.config, width, height)

                    save()
                    clipPath(path)

                    if (!state.isSelected) {
                        // 未选中节点：透出对齐的预模糊背景 + 清透水晶内体 + 弧面顶高光
                        val softBitmap = state.config.obtainSoftGlassBitmap()
                        if (softBitmap != null && !softBitmap.isRecycled) {
                            val root = rootView
                            val screenW = root?.width?.toFloat() ?: 0f
                            val screenH = root?.height?.toFloat() ?: 0f
                            if (screenW > 0f && screenH > 0f && softBitmap.width > 0 && softBitmap.height > 0) {
                                getLocationInWindow(windowLocation)
                                val scale = max(screenW / softBitmap.width, screenH / softBitmap.height)
                                val dx = (screenW - softBitmap.width * scale) * 0.5f - windowLocation[0]
                                val dy = (screenH - softBitmap.height * scale) * 0.5f - windowLocation[1]
                                backdropMatrix.reset()
                                backdropMatrix.setScale(scale, scale)
                                backdropMatrix.postTranslate(dx, dy)
                                drawBitmap(softBitmap, backdropMatrix, backdropBitmapPaint)
                            }
                        }

                        if (state.background == state.config.unselectedBackground && cachedGlassFillShader != null) {
                            paint.shader = cachedGlassFillShader
                        } else {
                            paint.shader = null
                            paint.color = state.background
                        }
                        drawPath(path, paint)

                        paint.shader = cachedGlassDomeShader
                        drawRoundRect(domeRect, radius * 0.72f, radius * 0.72f, paint)
                        paint.shader = null
                    } else {
                        // 已选中节点：饱满宝石透光液态玻璃 + 顶部白色弧面镜面高光
                        paint.color = ColorUtils.setAlphaComponent(state.background, 232)
                        drawPath(path, paint)

                        paint.shader = cachedSelectedDomeShader
                        drawRoundRect(domeRect, radius * 0.72f, radius * 0.72f, paint)
                        paint.shader = null
                    }
                    restore()

                    // 内部焦散微光 + 外圈对角菲涅尔高光细边
                    val innerRadius = (radius - density * 1.4f).coerceAtLeast(2f)
                    if (!state.isSelected) {
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = density * 0.9f
                        paint.shader = cachedGlassCausticShader
                        drawRoundRect(innerRimRect, innerRadius, innerRadius, paint)
                    }

                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = density * 1.15f
                    paint.shader = if (state.isSelected) cachedSelectedRimShader else cachedGlassRimShader
                    drawRoundRect(outerRimRect, radius, radius, paint)
                    paint.shader = null
                } else {
                    paint.setShadowLayer(
                        radius * 0.4f,
                        state.config.cardOffset,
                        state.config.cardOffset,
                        state.config.shadow
                    )

                    drawPath(path, paint)

                    if (!state.isSelected && state.config.cardBorderWidth > 0f) {
                        paint.clearShadowLayer()
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = state.config.cardBorderWidth
                        paint.color = state.config.cardBorder
                        drawPath(path, paint)
                    }
                }

                clipPath(path)
            }
        }

        super.draw(canvas)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val state = state ?: return

        val paint = state.paint

        val width = width.toFloat()
        val height = height.toFloat()

        // 先重置画笔再进行测量，避免 draw() 遗留的描边（STROKE）或阴影影响文字宽度计算
        paint.reset()
        paint.isAntiAlias = true
        paint.textSize = state.config.textSize

        val contentWidth = (width -
                state.config.layoutPadding * 2 -
                state.config.contentPadding * 2)
            .coerceAtLeast(0f)

        val delayCount = if (state.delayText.isEmpty() || contentWidth <= 0f) {
            0
        } else {
            paint.breakText(state.delayText, true, contentWidth, null)
        }
        val delayWidth = if (delayCount > 0) {
            paint.measureText(state.delayText, 0, delayCount)
        } else {
            0f
        }

        val delayGap = if (delayCount > 0) state.config.textMargin else 0f
        val mainTextWidth = (contentWidth - delayWidth - delayGap).coerceAtLeast(0f)

        val displayTitle = ellipsizeToFit(state.title, paint, mainTextWidth)
        val displaySubtitle = ellipsizeToFit(state.subtitle, paint, mainTextWidth)

        val textOffset = (paint.descent() + paint.ascent()) / 2

        if (delayCount > 0) {
            paint.color = state.delayColor
            val x = width - state.config.layoutPadding - state.config.contentPadding - delayWidth
            val y = height / 2f - textOffset

            canvas.drawText(state.delayText, 0, delayCount, x, y, paint)
        }

        if (displayTitle.isNotEmpty()) {
            paint.color = state.controls
            val x = state.config.layoutPadding + state.config.contentPadding
            val y = state.config.layoutPadding +
                    (height - state.config.layoutPadding * 2) / 3f - textOffset

            canvas.drawText(displayTitle, 0, displayTitle.length, x, y, paint)
        }

        if (displaySubtitle.isNotEmpty()) {
            paint.color = state.subtextControls
            val x = state.config.layoutPadding + state.config.contentPadding
            val y = state.config.layoutPadding +
                    (height - state.config.layoutPadding * 2) / 3f * 2 - textOffset

            canvas.drawText(displaySubtitle, 0, displaySubtitle.length, x, y, paint)
        }
    }

    /**
     * 按最大可用宽度从左向右裁切单行文案；放得下时原样返回，超宽时安全补齐省略号且不拆断 Emoji。
     */
    private fun ellipsizeToFit(
        text: String,
        paint: TextPaint,
        maxWidth: Float,
    ): CharSequence {
        if (text.isEmpty() || maxWidth <= 0f) {
            return ""
        }

        if (paint.measureText(text) <= maxWidth) {
            return text
        }

        return TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END)
    }

    private fun ensureGlassShaders(config: ProxyViewConfig, width: Float, height: Float) {
        if (cachedShaderWidth == width &&
            cachedShaderHeight == height &&
            cachedShaderBackground == config.background &&
            cachedShaderNight == config.isNight &&
            cachedGlassFillShader != null
        ) {
            return
        }

        val pad = config.layoutPadding
        val left = pad
        val top = pad
        val right = (width - pad).coerceAtLeast(left + 1f)
        val bottom = (height - pad).coerceAtLeast(top + 1f)
        val cardW = right - left
        val cardH = bottom - top

        val halfStroke = density * 1.15f * 0.5f
        outerRimRect.set(left + halfStroke, top + halfStroke, right - halfStroke, bottom - halfStroke)
        val innerInset = density * 1.4f
        innerRimRect.set(left + innerInset, top + innerInset, right - innerInset, bottom - innerInset)
        val domeInsetX = min(density * 5f, cardW * 0.1f)
        domeRect.set(left + domeInsetX, top + density * 1.1f, right - domeInsetX, top + cardH * 0.44f)

        val palette = SoftGlassDrawable.resolveGlassPalette(config.background, config.isNight)

        cachedGlassFillShader = LinearGradient(
            left, top, left, bottom,
            intArrayOf(palette.fillTop, palette.fillMid, palette.fillBottom),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        cachedGlassDomeShader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            palette.domeGlossTop,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        cachedGlassCausticShader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(Color.TRANSPARENT, palette.causticMid, palette.causticBottom),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        cachedGlassRimShader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(palette.rimTop, palette.rimMid, palette.rimBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        cachedSelectedDomeShader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            Color.argb(if (config.isNight) 68 else 96, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        cachedSelectedRimShader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(Color.argb(195, 255, 255, 255), Color.argb(68, 255, 255, 255), Color.argb(155, 255, 255, 255)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        cachedShaderWidth = width
        cachedShaderHeight = height
        cachedShaderBackground = config.background
        cachedShaderNight = config.isNight
    }
}
