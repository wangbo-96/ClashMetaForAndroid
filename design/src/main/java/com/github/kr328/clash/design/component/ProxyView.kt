package com.github.kr328.clash.design.component

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.common.compat.getDrawableCompat
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.view.SoftGlassDrawable
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 代理节点自定义液态玻璃卡片视图（8×2 极细小字号紧凑布局）：
 * - 单列 / 双列 / 三列统一呈现圆角液态玻璃质感（未选中呈清透水晶玻璃，选中呈发光主题宝石玻璃）；
 * - 第一行全宽单行展示节点标题（11sp Medium / 10sp Medium），第二行左下协议类型 + 右下语义延迟胶囊，永不重叠。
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

    // 预分配复用矩形与字体度量，确保 120Hz 高速滑动零对象分配
    private val cardRect = RectF()
    private val shadowRect = RectF()
    private val glowOuterRect = RectF()
    private val glowInnerRect = RectF()
    private val domeRect = RectF()
    private val innerRimRect = RectF()
    private val outerRimRect = RectF()
    private val pillRect = RectF()
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titleFontMetrics = Paint.FontMetrics()
    private val subtitleFontMetrics = Paint.FontMetrics()
    private val delayFontMetrics = Paint.FontMetrics()

    // 复用 Shader 缓存，按尺寸、背景与日夜模式失效重建
    private var cachedShaderWidth: Float = -1f
    private var cachedShaderHeight: Float = -1f
    private var cachedShaderBackground: AppBackground? = null
    private var cachedShaderNight: Boolean = false
    private var cachedGlassFillShader: LinearGradient? = null
    private var cachedGlassDomeShader: LinearGradient? = null
    private var cachedGlassCausticShader: LinearGradient? = null
    private var cachedGlassRimShader: LinearGradient? = null
    private var cachedSelectedFillShader: LinearGradient? = null
    private var cachedSelectedSpotShader: RadialGradient? = null
    private var cachedSelectedDomeShader: LinearGradient? = null
    private var cachedSelectedRimShader: LinearGradient? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val state = state ?: return super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val config = state.config

        val width = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.UNSPECIFIED ->
                resources.displayMetrics.widthPixels
            MeasureSpec.AT_MOST, MeasureSpec.EXACTLY ->
                MeasureSpec.getSize(widthMeasureSpec)
            else ->
                throw IllegalArgumentException("invalid measure spec")
        }

        val paint = state.paint
        paint.reset()
        paint.isAntiAlias = true

        paint.textSize = config.textSize
        paint.typeface = config.titleTypeface
        paint.getFontMetrics(titleFontMetrics)
        val titleHeight = titleFontMetrics.descent - titleFontMetrics.ascent

        paint.textSize = config.subtitleTextSize
        paint.typeface = config.subtitleTypeface
        paint.getFontMetrics(subtitleFontMetrics)
        val subtitleHeight = subtitleFontMetrics.descent - subtitleFontMetrics.ascent

        val pillHeight = subtitleHeight + config.delayPillPaddingVertical * 2f
        val computedInnerHeight = config.contentPaddingVertical * 2f +
            titleHeight +
            config.textMargin +
            pillHeight
        val innerHeight = max(computedInnerHeight, config.minCardInnerHeight)
        val exceptHeight = ceil(config.layoutPadding * 2f + innerHeight).toInt()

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

        if (state.update(false)) {
            postInvalidate()
        }

        val width = width.toFloat()
        val height = height.toFloat()
        if (width <= 0f || height <= 0f) {
            super.draw(canvas)
            return
        }

        val config = state.config
        val pad = config.layoutPadding
        val radius = config.cardRadius
        val path = state.path
        val paint = state.paint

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

        ensureGlassShaders(config, width, height)

        val sel = state.selectedProgress.coerceIn(0f, 1f)
        val innerRadius = (radius - density * 1.35f).coerceAtLeast(2f)

        // 1. 浅色模式下为未选中卡片叠极轻的悬浮柔影；选中态在 4dp 边距内绘制硬件加速发光宝石外晕
        paint.reset()
        paint.isAntiAlias = true
        if (!config.isNight && sel < 0.999f) {
            paint.style = Paint.Style.FILL
            val shadowAlpha = ((if (config.background.isCustomVisual) 13 else 16) * (1f - sel)).toInt()
            if (shadowAlpha > 0) {
                paint.color = Color.argb(shadowAlpha, 12, 34, 30)
                canvas.drawRoundRect(shadowRect, radius, radius, paint)
            }
        }
        if (sel > 0.001f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density * 1.8f
            val outerGlowAlpha = ((if (config.isNight) 34 else 22) * sel).toInt()
            if (outerGlowAlpha > 0) {
                paint.color = ColorUtils.setAlphaComponent(config.colorHeroEnd, outerGlowAlpha)
                canvas.drawRoundRect(glowOuterRect, radius + density * 1.4f, radius + density * 1.4f, paint)
            }
            paint.strokeWidth = density * 1.2f
            val innerGlowAlpha = ((if (config.isNight) 62 else 36) * sel).toInt()
            if (innerGlowAlpha > 0) {
                paint.color = ColorUtils.setAlphaComponent(config.colorHeroEnd, innerGlowAlpha)
                canvas.drawRoundRect(glowInnerRect, radius + density * 0.7f, radius + density * 0.7f, paint)
            }
        }

        // 2. 卡片主体裁剪绘制：未选中清透液态玻璃 + 选中宝石透光液态玻璃平滑叠加
        canvas.save()
        canvas.clipPath(path)

        if (sel < 0.999f) {
            if (config.background == AppBackground.CustomImage) {
                val softBitmap = config.obtainSoftGlassBitmap()
                if (softBitmap != null && !softBitmap.isRecycled) {
                    drawScreenAlignedBackdrop(canvas, softBitmap)
                }
            }

            paint.style = Paint.Style.FILL
            paint.shader = cachedGlassFillShader
            paint.alpha = 255
            canvas.drawPath(path, paint)

            paint.shader = cachedGlassDomeShader
            canvas.drawRoundRect(domeRect, radius * 0.72f, radius * 0.72f, paint)
            paint.shader = null
        }

        if (sel > 0.001f) {
            val selectedAlpha = (sel * 255f).toInt().coerceIn(0, 255)
            paint.style = Paint.Style.FILL
            paint.shader = cachedSelectedFillShader
            paint.alpha = selectedAlpha
            canvas.drawPath(path, paint)

            paint.shader = cachedSelectedSpotShader
            paint.alpha = selectedAlpha
            canvas.drawRoundRect(cardRect, radius, radius, paint)

            paint.shader = cachedSelectedDomeShader
            paint.alpha = selectedAlpha
            canvas.drawRoundRect(domeRect, radius * 0.72f, radius * 0.72f, paint)
            paint.shader = null
            paint.alpha = 255
        }

        canvas.restore()

        // 3. 内部焦散折射微光 + 外圈对角菲涅尔镜面高光细边
        if (sel < 0.999f) {
            val unselectedAlpha = ((1f - sel) * 255f).toInt().coerceIn(0, 255)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density * 0.85f
            paint.shader = cachedGlassCausticShader
            paint.alpha = unselectedAlpha
            canvas.drawRoundRect(innerRimRect, innerRadius, innerRadius, paint)

            paint.strokeWidth = density * 1.05f
            paint.shader = cachedGlassRimShader
            paint.alpha = unselectedAlpha
            canvas.drawRoundRect(outerRimRect, radius, radius, paint)
            paint.shader = null
            paint.alpha = 255
        }

        if (sel > 0.001f) {
            val selectedAlpha = (sel * 255f).toInt().coerceIn(0, 255)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density * 1.15f
            paint.shader = cachedSelectedRimShader
            paint.alpha = selectedAlpha
            canvas.drawRoundRect(outerRimRect, radius, radius, paint)
            paint.shader = null
            paint.alpha = 255
        }

        // 裁剪后续前景点击水波纹到圆角卡片内部，避免矩形水波纹溢出
        canvas.save()
        canvas.clipPath(path)
        super.draw(canvas)
        canvas.restore()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val state = state ?: return
        val config = state.config
        val paint = state.paint

        val width = width.toFloat()
        val height = height.toFloat()
        val pad = config.layoutPadding
        val padH = config.contentPadding
        val contentLeft = pad + padH
        val contentRight = width - pad - padH
        val contentWidth = (contentRight - contentLeft).coerceAtLeast(0f)
        if (contentWidth <= 0f) return

        // 重置画笔并分别计算第一行标题与第二行协议/延迟胶囊的垂直基线
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        paint.textSize = config.textSize
        paint.typeface = config.titleTypeface
        paint.getFontMetrics(titleFontMetrics)
        val titleHeight = titleFontMetrics.descent - titleFontMetrics.ascent

        paint.textSize = config.subtitleTextSize
        paint.typeface = config.subtitleTypeface
        paint.getFontMetrics(subtitleFontMetrics)
        val subtitleHeight = subtitleFontMetrics.descent - subtitleFontMetrics.ascent

        paint.typeface = config.delayTypeface
        paint.getFontMetrics(delayFontMetrics)
        val delayTextHeight = delayFontMetrics.descent - delayFontMetrics.ascent

        val pillPadH = config.delayPillPaddingHorizontal
        val pillPadV = config.delayPillPaddingVertical
        val pillHeight = max(subtitleHeight, delayTextHeight) + pillPadV * 2f
        val blockHeight = titleHeight + config.textMargin + pillHeight

        val cardTop = pad
        val cardInnerHeight = (height - pad * 2f).coerceAtLeast(blockHeight)
        val contentTop = cardTop + (cardInnerHeight - blockHeight) * 0.5f

        val row1CenterY = contentTop + titleHeight * 0.5f
        val row2CenterY = contentTop + titleHeight + config.textMargin + pillHeight * 0.5f

        // 第一行：节点标题全宽单行展示（11sp Medium / 10sp Medium）
        paint.textSize = config.textSize
        paint.typeface = config.titleTypeface
        paint.color = state.controls
        val displayTitle = ellipsizeToFit(state.title, paint, contentWidth)
        if (displayTitle.isNotEmpty()) {
            val titleBaseline = row1CenterY - (titleFontMetrics.ascent + titleFontMetrics.descent) * 0.5f
            canvas.drawText(displayTitle, 0, displayTitle.length, contentLeft, titleBaseline, paint)
        }

        // 第二行右侧：延迟语义胶囊徽章（仅 delay > 0 时绘制）
        var delayPillWidth = 0f
        if (state.delayText.isNotEmpty()) {
            paint.textSize = config.subtitleTextSize
            paint.typeface = config.delayTypeface
            val maxDelayTextWidth = (contentWidth - pillPadH * 2f).coerceAtLeast(0f)
            val displayDelay = ellipsizeToFit(state.delayText, paint, maxDelayTextWidth)
            if (displayDelay.isNotEmpty()) {
                val measuredDelayW = paint.measureText(displayDelay, 0, displayDelay.length)
                delayPillWidth = (measuredDelayW + pillPadH * 2f).coerceAtMost(contentWidth)

                val pillLeft = contentRight - delayPillWidth
                val pillTop = row2CenterY - pillHeight * 0.5f
                val pillBottom = row2CenterY + pillHeight * 0.5f
                val pillRadius = pillHeight * 0.5f
                pillRect.set(pillLeft, pillTop, contentRight, pillBottom)

                if (Color.alpha(state.delayPillBackground) > 0) {
                    pillPaint.style = Paint.Style.FILL
                    pillPaint.color = state.delayPillBackground
                    canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillPaint)
                }
                if (Color.alpha(state.delayPillStroke) > 0) {
                    val strokeW = density * 0.6f
                    val halfStroke = strokeW * 0.5f
                    pillPaint.style = Paint.Style.STROKE
                    pillPaint.strokeWidth = strokeW
                    pillPaint.color = state.delayPillStroke
                    pillRect.inset(halfStroke, halfStroke)
                    canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillPaint)
                }

                paint.color = state.delayColor
                val delayX = pillLeft + (delayPillWidth - measuredDelayW) * 0.5f
                val delayBaseline = row2CenterY - (delayFontMetrics.ascent + delayFontMetrics.descent) * 0.5f
                canvas.drawText(displayDelay, 0, displayDelay.length, delayX, delayBaseline, paint)
            }
        }

        // 第二行左侧：协议类型副标题（严格扣除右侧延迟胶囊宽度与安全间距，杜绝重叠）
        val subtitleMaxWidth = if (delayPillWidth > 0f) {
            (contentWidth - delayPillWidth - config.delayGap).coerceAtLeast(0f)
        } else {
            contentWidth
        }
        if (subtitleMaxWidth > 0f && state.subtitle.isNotEmpty()) {
            paint.textSize = config.subtitleTextSize
            paint.typeface = config.subtitleTypeface
            paint.color = state.subtextControls
            val displaySubtitle = ellipsizeToFit(state.subtitle, paint, subtitleMaxWidth)
            if (displaySubtitle.isNotEmpty()) {
                val subtitleBaseline = row2CenterY - (subtitleFontMetrics.ascent + subtitleFontMetrics.descent) * 0.5f
                canvas.drawText(displaySubtitle, 0, displaySubtitle.length, contentLeft, subtitleBaseline, paint)
            }
        }
    }

    private fun drawScreenAlignedBackdrop(canvas: Canvas, bitmap: android.graphics.Bitmap) {
        val root = rootView ?: return
        val screenW = root.width.toFloat()
        val screenH = root.height.toFloat()
        if (screenW <= 0f || screenH <= 0f || bitmap.width <= 0 || bitmap.height <= 0) return

        getLocationInWindow(windowLocation)
        val scale = max(screenW / bitmap.width, screenH / bitmap.height)
        val dx = (screenW - bitmap.width * scale) * 0.5f - windowLocation[0]
        val dy = (screenH - bitmap.height * scale) * 0.5f - windowLocation[1]
        backdropMatrix.reset()
        backdropMatrix.setScale(scale, scale)
        backdropMatrix.postTranslate(dx, dy)
        canvas.drawBitmap(bitmap, backdropMatrix, backdropBitmapPaint)
    }

    /**
     * 按最大可用宽度裁切单行文案；放得下时原样返回，超宽时补齐省略号且不拆断 Emoji 代理对。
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

        cardRect.set(left, top, right, bottom)
        shadowRect.set(left + density * 0.4f, top + density * 1.2f, right - density * 0.4f, bottom + density * 1.4f)
        val outerExpand = min(pad * 0.58f, density * 2.1f)
        val innerExpand = min(pad * 0.30f, density * 1.0f)
        glowOuterRect.set(left - outerExpand, top - outerExpand, right + outerExpand, bottom + outerExpand)
        glowInnerRect.set(left - innerExpand, top - innerExpand, right + innerExpand, bottom + innerExpand)

        val halfStroke = density * 1.05f * 0.5f
        outerRimRect.set(left + halfStroke, top + halfStroke, right - halfStroke, bottom - halfStroke)
        val innerInset = density * 1.35f
        innerRimRect.set(left + innerInset, top + innerInset, right - innerInset, bottom - innerInset)
        val domeInsetX = min(density * 5f, cardW * 0.1f)
        domeRect.set(left + domeInsetX, top + density * 1.0f, right - domeInsetX, top + cardH * 0.46f)

        val palette = resolveUnselectedPalette(config.background, config.isNight)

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

        val isCustom = config.background.isCustomVisual
        val jewelStart = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(config.colorHeroStart, Color.WHITE, if (config.isNight) 0.10f else 0.14f),
            if (isCustom) 228 else 242
        )
        val jewelEnd = ColorUtils.setAlphaComponent(
            config.colorHeroEnd,
            if (isCustom) 220 else 236
        )
        cachedSelectedFillShader = LinearGradient(
            left, top, right, bottom,
            jewelStart,
            jewelEnd,
            Shader.TileMode.CLAMP
        )
        cachedSelectedSpotShader = RadialGradient(
            left + cardW * 0.22f,
            top + cardH * 0.18f,
            max(cardW * 0.58f, cardH * 0.90f),
            Color.argb(if (config.isNight) 58 else 82, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        cachedSelectedDomeShader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            Color.argb(if (config.isNight) 68 else 102, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        cachedSelectedRimShader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(
                Color.argb(215, 255, 255, 255),
                Color.argb(78, 255, 255, 255),
                Color.argb(175, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        cachedShaderWidth = width
        cachedShaderHeight = height
        cachedShaderBackground = config.background
        cachedShaderNight = config.isNight
    }

    /**
     * 默认背景下同样使用清透磨砂液态玻璃色板，自定义背景复用全局 SoftGlassDrawable 色板。
     */
    private fun resolveUnselectedPalette(
        background: AppBackground,
        isNight: Boolean,
    ): SoftGlassDrawable.Companion.GlassPalette {
        if (background.isCustomVisual) {
            return SoftGlassDrawable.resolveGlassPalette(background, isNight)
        }
        return if (isNight) {
            SoftGlassDrawable.Companion.GlassPalette(
                fillTop = Color.argb(228, 28, 42, 40),
                fillMid = Color.argb(224, 20, 31, 29),
                fillBottom = Color.argb(232, 24, 36, 34),
                domeGlossTop = Color.argb(40, 255, 255, 255),
                ambientSpot = Color.argb(26, 94, 234, 212),
                causticMid = Color.argb(32, 94, 234, 212),
                causticBottom = Color.argb(52, 255, 255, 255),
                rimTop = Color.argb(108, 255, 255, 255),
                rimMid = Color.argb(46, 94, 160, 152),
                rimBottom = Color.argb(78, 255, 255, 255),
            )
        } else {
            SoftGlassDrawable.Companion.GlassPalette(
                fillTop = Color.argb(242, 255, 255, 255),
                fillMid = Color.argb(232, 248, 252, 251),
                fillBottom = Color.argb(240, 253, 255, 254),
                domeGlossTop = Color.argb(190, 255, 255, 255),
                ambientSpot = Color.argb(95, 255, 255, 255),
                causticMid = Color.argb(40, 148, 196, 188),
                causticBottom = Color.argb(150, 255, 255, 255),
                rimTop = Color.argb(255, 255, 255, 255),
                rimMid = Color.argb(176, 208, 222, 219),
                rimBottom = Color.argb(225, 255, 255, 255),
            )
        }
    }
}
