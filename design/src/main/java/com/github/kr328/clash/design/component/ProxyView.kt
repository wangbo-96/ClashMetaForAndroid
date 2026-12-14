package com.github.kr328.clash.design.component

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import com.github.kr328.clash.common.compat.getDrawableCompat

/**
 * 代理节点自定义卡片视图（支持平滑大圆角、柔和描边与延迟语义色）。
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

        // 绘制卡片背景与柔和描边
        canvas.apply {
            if (state.config.proxyLine == 1) {
                drawRect(0f, 0f, width, height, paint)
            } else {
                val path = state.path

                path.reset()

                path.addRoundRect(
                    state.config.layoutPadding,
                    state.config.layoutPadding,
                    width - state.config.layoutPadding,
                    height - state.config.layoutPadding,
                    state.config.cardRadius,
                    state.config.cardRadius,
                    Path.Direction.CW,
                )

                paint.setShadowLayer(
                    state.config.cardRadius * 0.4f,
                    state.config.cardOffset,
                    state.config.cardOffset,
                    state.config.shadow
                )

                drawPath(path, paint)

                // 未选中卡片绘制细腻的 1dp 圆角描边，提升明暗双色下的卡片边界质感
                if (!state.isSelected && state.config.cardBorderWidth > 0f) {
                    paint.clearShadowLayer()
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = state.config.cardBorderWidth
                    paint.color = state.config.cardBorder
                    drawPath(path, paint)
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

        // 从前向后测量延迟文案宽度（原 measureForwards=false 会从末尾倒算字符数）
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

        // 名称与延迟之间仅保留一份间距；无延迟文案时不预留空白，把宽度全部留给节点名称
        val delayGap = if (delayCount > 0) state.config.textMargin else 0f
        val mainTextWidth = (contentWidth - delayWidth - delayGap).coerceAtLeast(0f)

        // 按可用宽度从左向右裁切标题与副标题，避免国旗等 Emoji 导致前缀被过早截断
        val displayTitle = ellipsizeToFit(state.title, paint, mainTextWidth)
        val displaySubtitle = ellipsizeToFit(state.subtitle, paint, mainTextWidth)

        val textOffset = (paint.descent() + paint.ascent()) / 2

        // 绘制延迟（使用语义颜色）
        if (delayCount > 0) {
            paint.color = state.delayColor
            val x = width - state.config.layoutPadding - state.config.contentPadding - delayWidth
            val y = height / 2f - textOffset

            canvas.drawText(state.delayText, 0, delayCount, x, y, paint)
        }

        // 绘制节点名称
        if (displayTitle.isNotEmpty()) {
            paint.color = state.controls
            val x = state.config.layoutPadding + state.config.contentPadding
            val y = state.config.layoutPadding +
                    (height - state.config.layoutPadding * 2) / 3f - textOffset

            canvas.drawText(displayTitle, 0, displayTitle.length, x, y, paint)
        }

        // 绘制节点协议类型/子状态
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
}
