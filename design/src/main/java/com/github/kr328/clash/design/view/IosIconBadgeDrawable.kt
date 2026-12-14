package com.github.kr328.clash.design.view

import android.content.Context
import android.content.res.ColorStateList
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
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.widget.ImageViewCompat
import com.github.kr328.clash.common.compat.getDrawableCompat
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.resolveThemedColor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 仿 iOS 26 液态玻璃主题色图标徽章 Drawable：
 * 1. 使用苹果标志性的连续平滑圆角（Squircle 三次贝塞尔超椭圆轮廓）或正圆透镜；
 * 2. 统一以当前主题色叠合半透明水晶底、顶部弧面高光与左上方折射聚光；
 * 3. 外圈绘制对角菲涅尔高光细边，呈现晶莹通透的立体液态玻璃图标底座；
 * 4. 可直接作为容器背景，也可内嵌居中着色的图标符号（用于二级设置、表单与列表条目）。
 */
class IosIconBadgeDrawable(
    private val context: Context,
    private val tone: Tone = Tone.Primary,
    private val isNight: Boolean,
    private val shape: Shape = Shape.Squircle,
    private val glyph: Drawable? = null,
    private val glyphScale: Float = 0.54f,
    private val tintGlyph: Boolean = true,
) : Drawable() {

    /**
     * 徽章几何形态：苹果连续圆角方形（Squircle）或正圆玻璃徽章。
     */
    enum class Shape {
        Squircle,
        Circle,
    }

    /**
     * 徽章视觉样式：各页面功能图标统一使用主题色（Primary），
     * 仅保留首页停止态中性灰（Neutral）、运行态宝石大卡白底（OnJewel）与品牌 Logo 水晶环（BrandCrystal）。
     */
    enum class Tone {
        Primary,
        Neutral,
        OnJewel,
        BrandCrystal,
    }

    private val density: Float = context.resources.displayMetrics.density
    private val rimWidthPx: Float = density * 1.05f

    private val badgeRect = RectF()
    private val rimRect = RectF()
    private val domeRect = RectF()
    private val badgePath = Path()
    private val rimPath = Path()

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = rimWidthPx
    }

    private val preparedGlyph: Drawable? = glyph?.mutate()?.let { raw ->
        DrawableCompat.wrap(raw).also { drawable ->
            if (tintGlyph) {
                DrawableCompat.setTint(drawable, resolveGlyphColor(context, tone, isNight))
            }
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        val width = (right - left).coerceAtLeast(1f)
        val height = (bottom - top).coerceAtLeast(1f)
        val minSide = min(width, height)

        badgeRect.set(left, top, right, bottom)

        val halfRim = rimWidthPx * 0.5f
        rimRect.set(left + halfRim, top + halfRim, right - halfRim, bottom - halfRim)

        // 顶部柔和液面反光带，占徽章上半区域约 46%
        val domeInsetX = minSide * 0.08f
        domeRect.set(
            left + domeInsetX,
            top + density * 0.8f,
            right - domeInsetX,
            top + height * 0.48f
        )

        badgePath.reset()
        rimPath.reset()
        if (shape == Shape.Circle) {
            badgePath.addOval(badgeRect, Path.Direction.CW)
            rimPath.addOval(rimRect, Path.Direction.CW)
        } else {
            // 苹果图标标准连续圆角比例约为边长的 28.5%
            val cornerRadius = minSide * 0.285f
            buildSquirclePath(badgePath, badgeRect, cornerRadius)
            buildSquirclePath(rimPath, rimRect, (cornerRadius - halfRim).coerceAtLeast(2f))
        }

        updateShaders(left, top, right, bottom, width, height, minSide)

        // 若内嵌了图标符号，按光学比例居中摆放
        if (preparedGlyph != null) {
            val iconSize = (minSide * glyphScale).roundToInt().coerceAtLeast(1)
            val iconLeft = bounds.left + ((bounds.width() - iconSize) / 2f).roundToInt()
            val iconTop = bounds.top + ((bounds.height() - iconSize) / 2f).roundToInt()
            preparedGlyph.setBounds(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)
        }
    }

    private fun updateShaders(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        width: Float,
        height: Float,
        minSide: Float,
    ) {
        val accent = resolveBaseColor(context, tone, isNight)

        if (tone == Tone.OnJewel) {
            // 运行中宝石大卡上的纯白通透液态玻璃徽章
            bodyPaint.shader = LinearGradient(
                left, top, left, bottom,
                intArrayOf(
                    Color.argb(if (isNight) 68 else 86, 255, 255, 255),
                    Color.argb(if (isNight) 40 else 52, 255, 255, 255),
                    Color.argb(if (isNight) 58 else 70, 255, 255, 255),
                ),
                floatArrayOf(0f, 0.54f, 1f),
                Shader.TileMode.CLAMP
            )
            spotPaint.shader = RadialGradient(
                left + width * 0.28f,
                top + height * 0.20f,
                minSide * 0.72f,
                Color.argb(if (isNight) 72 else 96, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            domePaint.shader = LinearGradient(
                0f, domeRect.top, 0f, domeRect.bottom,
                Color.argb(if (isNight) 66 else 92, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            rimPaint.shader = LinearGradient(
                left, top, right, bottom,
                intArrayOf(
                    Color.argb(215, 255, 255, 255),
                    Color.argb(72, 255, 255, 255),
                    Color.argb(156, 255, 255, 255),
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            return
        }

        if (tone == Tone.BrandCrystal) {
            // 顶部品牌小猫 Logo 专用水晶玻璃圆环底座，随当前主题色微调玻璃折射光泽
            val bodyTop = if (isNight) {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.rgb(26, 30, 36), accent, 0.20f), 205)
            } else {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accent, 0.10f), 232)
            }
            val bodyMid = if (isNight) {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.rgb(18, 22, 27), accent, 0.14f), 186)
            } else {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accent, 0.16f), 210)
            }
            val bodyBottom = if (isNight) {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.rgb(24, 28, 34), accent, 0.24f), 210)
            } else {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accent, 0.12f), 226)
            }

            bodyPaint.shader = LinearGradient(
                left, top, left, bottom,
                intArrayOf(bodyTop, bodyMid, bodyBottom),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            spotPaint.shader = RadialGradient(
                left + width * 0.28f,
                top + height * 0.22f,
                minSide * 0.68f,
                Color.argb(if (isNight) 58 else 150, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            domePaint.shader = LinearGradient(
                0f, domeRect.top, 0f, domeRect.bottom,
                Color.argb(if (isNight) 52 else 140, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            rimPaint.shader = LinearGradient(
                left, top, right, bottom,
                intArrayOf(
                    Color.argb(if (isNight) 156 else 255, 255, 255, 255),
                    ColorUtils.setAlphaComponent(accent, if (isNight) 72 else 74),
                    Color.argb(if (isNight) 110 else 220, 255, 255, 255),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            return
        }

        // 标准 iOS 26 液态玻璃主题色徽章：柔和通透的主题着色玻璃 + 镜面顶光 + 菲涅尔高光细边
        val topFill: Int
        val midFill: Int
        val bottomFill: Int
        if (isNight) {
            val darkGlassBase = Color.rgb(26, 30, 36)
            topFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(darkGlassBase, accent, 0.34f), 198)
            midFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(darkGlassBase, accent, 0.22f), 174)
            bottomFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(darkGlassBase, accent, 0.30f), 192)
        } else {
            // 浅色下将主题色与清透白水晶柔合，统一克制又不刺眼
            topFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accent, 0.16f), 226)
            midFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accent, 0.23f), 206)
            bottomFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accent, 0.19f), 220)
        }

        bodyPaint.shader = LinearGradient(
            left, top, left, bottom,
            intArrayOf(topFill, midFill, bottomFill),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // 左上角柔和液态高光聚点
        spotPaint.shader = RadialGradient(
            left + width * 0.26f,
            top + height * 0.18f,
            minSide * 0.72f,
            Color.argb(if (isNight) 54 else 148, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // 顶部柔和液面弧形反光
        domePaint.shader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            Color.argb(if (isNight) 44 else 132, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // 外圈对角菲涅尔玻璃反光边（左上白亮 -> 中部淡主题色折射 -> 右下回弹微光）
        val rimTop = if (isNight) {
            ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, Color.WHITE, 0.62f), 148)
        } else {
            Color.argb(242, 255, 255, 255)
        }
        val rimMid = ColorUtils.setAlphaComponent(accent, if (isNight) 68 else 66)
        val rimBottom = if (isNight) {
            ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, Color.WHITE, 0.45f), 108)
        } else {
            ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, Color.WHITE, 0.72f), 196)
        }

        rimPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(rimTop, rimMid, rimBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return

        canvas.save()
        canvas.clipPath(badgePath)
        canvas.drawPath(badgePath, bodyPaint)
        canvas.drawPath(badgePath, spotPaint)
        canvas.drawRoundRect(domeRect, domeRect.height() * 0.6f, domeRect.height() * 0.6f, domePaint)
        canvas.restore()

        canvas.drawPath(rimPath, rimPaint)
        preparedGlyph?.draw(canvas)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        spotPaint.alpha = alpha
        domePaint.alpha = alpha
        rimPaint.alpha = alpha
        preparedGlyph?.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        preparedGlyph?.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        /**
         * 用 4 段对称三次贝塞尔曲线构造贴近 Apple iOS 连续圆角（Squircle）的轮廓路径。
         */
        private fun buildSquirclePath(path: Path, rect: RectF, radius: Float) {
            val l = rect.left
            val t = rect.top
            val r = rect.right
            val b = rect.bottom
            val maxR = min(rect.width(), rect.height()) * 0.5f
            val corner = radius.coerceIn(0f, maxR)

            // 连续圆角提前切入点（约 1.28 倍半径），消除直线到圆弧的曲率突变
            val lead = (corner * 1.28f).coerceAtMost(maxR)
            val handle = corner * 0.56f

            path.moveTo(l + lead, t)
            path.lineTo(r - lead, t)
            // 右上连续圆角
            path.cubicTo(r - handle, t, r, t + handle, r, t + lead)
            path.lineTo(r, b - lead)
            // 右下连续圆角
            path.cubicTo(r, b - handle, r - handle, b, r - lead, b)
            path.lineTo(l + lead, b)
            // 左下连续圆角
            path.cubicTo(l + handle, b, l, b - handle, l, b - lead)
            path.lineTo(l, t + lead)
            // 左上连续圆角
            path.cubicTo(l, t + handle, l + handle, t, l + lead, t)
            path.close()
        }

        /**
         * 解析各徽章样式在浅/深模式下的基底色，用于着色玻璃与边缘折射高光。
         */
        fun resolveBaseColor(context: Context, tone: Tone, isNight: Boolean): Int {
            return when (tone) {
                Tone.Primary, Tone.BrandCrystal -> context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
                Tone.Neutral -> if (isNight) Color.rgb(152, 162, 179) else Color.rgb(107, 114, 128)
                Tone.OnJewel -> Color.WHITE
            }
        }

        /**
         * 解析各徽章样式对应的清晰高对比度前景图标色，使用同色系容器前景色保证浅/深模式都清晰锐利。
         */
        fun resolveGlyphColor(context: Context, tone: Tone, isNight: Boolean): Int {
            return when (tone) {
                Tone.Primary, Tone.BrandCrystal -> context.resolveThemedColor(R.attr.colorClashOnPrimaryContainer)
                Tone.Neutral -> if (isNight) Color.rgb(226, 232, 240) else Color.rgb(71, 85, 105)
                Tone.OnJewel -> context.resolveThemedColor(com.google.android.material.R.attr.colorOnPrimary)
            }
        }

        /**
         * 为指定图标底座容器应用 iOS 26 液态玻璃主题色徽章，并同步着色其内部图标。
         */
        fun applyToBadge(
            badgeContainer: View,
            iconView: ImageView?,
            tone: Tone = Tone.Primary,
            isNight: Boolean = AppBackgroundManager.isNightTheme(badgeContainer.context),
            shape: Shape = Shape.Squircle,
        ) {
            val context = badgeContainer.context
            badgeContainer.background = IosIconBadgeDrawable(
                context = context,
                tone = tone,
                isNight = isNight,
                shape = shape,
            )
            if (iconView != null && tone != Tone.BrandCrystal) {
                val glyphColor = resolveGlyphColor(context, tone, isNight)
                ImageViewCompat.setImageTintList(iconView, ColorStateList.valueOf(glyphColor))
            }
        }

        /**
         * 将二级设置页、表单或列表条目的原始图标统一包装成主题色 iOS 26 液态玻璃圆角徽章。
         */
        fun wrapForRow(
            context: Context,
            iconDrawable: Drawable?,
            tone: Tone = Tone.Primary,
            isNight: Boolean = AppBackgroundManager.isNightTheme(context),
        ): Drawable? {
            if (iconDrawable == null) return null
            if (iconDrawable is IosIconBadgeDrawable) return iconDrawable

            return IosIconBadgeDrawable(
                context = context,
                tone = tone,
                isNight = isNight,
                shape = Shape.Squircle,
                glyph = iconDrawable,
                glyphScale = 0.56f,
                tintGlyph = true,
            )
        }

        /**
         * 按资源 ID 加载图标并统一包装为主题色 iOS 液态玻璃徽章，适合代码构建的列表条目。
         */
        fun createFromRes(
            context: Context,
            @DrawableRes iconRes: Int,
            tone: Tone = Tone.Primary,
            isNight: Boolean = AppBackgroundManager.isNightTheme(context),
        ): Drawable? {
            val raw = context.getDrawableCompat(iconRes) ?: return null
            return wrapForRow(
                context = context,
                iconDrawable = raw,
                tone = tone,
                isNight = isNight,
            )
        }
    }
}
