package com.github.kr328.clash.design.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.resolveThemedColor

/**
 * 顶部标题栏容器：
 * - 默认背景保持原有纯色；
 * - 自定义背景模式下，页面位于顶部时完全透明，让背景自然通透至状态栏；
 *   开始向下滚动后显现与全应用一致的 iOS 液态玻璃顶栏（水晶透明层 + 底部微光高光线）。
 */
class ActivityBarLayout @JvmOverloads constructor(
    context: Context,
    attributeSet: AttributeSet? = null,
    @AttrRes defStyleAttr: Int = 0,
    @StyleRes defStyleRes: Int = 0
) : FrameLayout(context, attributeSet, defStyleAttr, defStyleRes) {
    private val defaultBackgroundColor = context.resolveThemedColor(android.R.attr.windowBackground)
    private val density = resources.displayMetrics.density
    private var scrolledOverlayActive: Boolean = false
    private val backgroundChangeListener: () -> Unit = {
        refreshBackgroundStyle()
    }

    init {
        refreshBackgroundStyle()
    }

    /**
     * 由滚动监听触发：切换顶部栏是否进入“内容滚过下方”的液态玻璃遮罩态。
     */
    fun setScrolledOverlay(active: Boolean) {
        if (scrolledOverlayActive == active) return
        scrolledOverlayActive = active
        refreshBackgroundStyle()
    }

    /**
     * 按当前全局背景、日夜模式与滚动状态刷新顶部栏底色。
     */
    fun refreshBackgroundStyle() {
        val uiStore = UiStore(context)
        val appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)

        if (!appBackground.isCustomVisual) {
            alpha = 0.96f
            setBackgroundColor(defaultBackgroundColor)
            return
        }

        alpha = 1f
        if (!scrolledOverlayActive) {
            setBackgroundColor(Color.TRANSPARENT)
            return
        }

        val palette = SoftGlassDrawable.resolveGlassPalette(appBackground, isNight)
        background = LiquidHeaderDrawable(palette, density)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        AppBackgroundManager.addListener(backgroundChangeListener)
        refreshBackgroundStyle()
    }

    override fun onDetachedFromWindow() {
        AppBackgroundManager.removeListener(backgroundChangeListener)
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        super.dispatchTouchEvent(ev)

        return true
    }

    /**
     * 滚动后渐显的 iOS 液态玻璃顶栏底板：顶部通透渐变 + 下沿 1dp 柔和菲涅尔反光细线。
     */
    private class LiquidHeaderDrawable(
        private val palette: SoftGlassDrawable.Companion.GlassPalette,
        private val density: Float,
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = density * 1.0f
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            if (bounds.isEmpty) return

            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()

            val topC = boostAlpha(palette.fillTop, 1.32f, 232)
            val bottomC = boostAlpha(palette.fillBottom, 1.12f, 206)
            fillPaint.shader = LinearGradient(0f, t, 0f, b, topC, bottomC, Shader.TileMode.CLAMP)
            hairlinePaint.shader = LinearGradient(
                l, 0f, r, 0f,
                intArrayOf(Color.TRANSPARENT, palette.rimTop, palette.rimBottom, Color.TRANSPARENT),
                floatArrayOf(0f, 0.25f, 0.75f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return
            canvas.drawRect(bounds, fillPaint)
            val y = bounds.bottom - hairlinePaint.strokeWidth * 0.5f
            canvas.drawLine(bounds.left.toFloat(), y, bounds.right.toFloat(), y, hairlinePaint)
        }

        private fun boostAlpha(color: Int, factor: Float, maxAlpha: Int): Int {
            val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, maxAlpha)
            return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
