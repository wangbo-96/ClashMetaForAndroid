package com.github.kr328.clash.design.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.getPixels
import com.google.android.material.card.MaterialCardView
import kotlin.math.max
import kotlin.math.min

/**
 * 仿 iOS 26 液态玻璃（Liquid Glass）圆角卡片 Drawable：
 * 1. 相册图片模式下按屏幕真实坐标透出并对齐预模糊折射底图；
 * 2. 叠清澈通透的水晶玻璃内体（融入当前背景色温，避免发灰发闷）；
 * 3. 上缘绘制柔和弧面镜面高光，内缘绘制细微主题色焦散微光；
 * 4. 外圈绘制对角双面菲涅尔高光细描边（左上与右下反光），呈现立体液态玻璃厚度。
 */
class SoftGlassDrawable(
    private val hostView: View,
    private val cornerRadiusPx: Float,
    private val background: AppBackground,
    private val isNight: Boolean,
    private val backgroundVersion: Long,
) : Drawable() {
    private val context: Context = hostView.context
    private val density: Float = context.resources.displayMetrics.density
    private val outerRimWidthPx: Float = density * 1.15f
    private val innerCausticWidthPx: Float = density * 0.9f

    private val clipPath = Path()
    private val cardRect = RectF()
    private val domeRect = RectF()
    private val innerRimRect = RectF()
    private val outerRimRect = RectF()
    private val windowLocation = IntArray(2)
    private val bitmapMatrix = Matrix()

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val domeGlossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ambientSpotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val innerCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = innerCausticWidthPx
    }
    private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = outerRimWidthPx
    }

    private var cachedSoftBitmap: Bitmap? = if (background == AppBackground.CustomImage) {
        AppBackgroundManager.getSoftGlassBitmap(context, isNight, backgroundVersion)
    } else {
        null
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        val width = (right - left).coerceAtLeast(1f)
        val height = (bottom - top).coerceAtLeast(1f)

        cardRect.set(left, top, right, bottom)

        val halfOuter = outerRimWidthPx * 0.5f
        outerRimRect.set(
            left + halfOuter,
            top + halfOuter,
            right - halfOuter,
            bottom - halfOuter
        )

        val innerInset = density * 1.5f
        innerRimRect.set(
            left + innerInset,
            top + innerInset,
            right - innerInset,
            bottom - innerInset
        )

        // 顶部液面高光限制最大高度为 40dp，确保在大型多行卡片（如设置页卡片）上同样优雅不抢文字
        val domeHeight = min(height * 0.42f, density * 40f)
        val domeInsetX = min(density * 6f, width * 0.08f)
        domeRect.set(
            left + domeInsetX,
            top + density * 1.2f,
            right - domeInsetX,
            top + domeHeight
        )

        clipPath.reset()
        clipPath.addRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        updateShaders(left, top, right, bottom, width, height)
    }

    private fun updateShaders(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        width: Float,
        height: Float,
    ) {
        val palette = resolveGlassPalette(background, isNight)

        // 1. 清透水晶三段纵渐变内体（上亮、中透、下微反光）
        bodyPaint.shader = LinearGradient(
            left, top, left, bottom,
            intArrayOf(palette.fillTop, palette.fillMid, palette.fillBottom),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // 2. 顶部液面弧形镜面高光
        domeGlossPaint.shader = LinearGradient(
            0f, domeRect.top, 0f, domeRect.bottom,
            palette.domeGlossTop,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // 3. 左上角轻微液态折射辉光
        val spotRadius = max(width * 0.58f, height * 0.55f)
        ambientSpotPaint.shader = RadialGradient(
            left + width * 0.18f,
            top + min(height * 0.22f, density * 28f),
            spotRadius,
            palette.ambientSpot,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // 4. 内部下缘焦散折射细光
        innerCausticPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(Color.TRANSPARENT, palette.causticMid, palette.causticBottom),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )

        // 5. 外圈对角双面菲涅尔高光细边（左上亮白 -> 中部通透 -> 右下反光）
        outerRimPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(palette.rimTop, palette.rimMid, palette.rimBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return

        canvas.save()
        canvas.clipPath(clipPath)

        // 相册图片模式下按卡片在窗口中的真实位置绘制预模糊折射底图
        if (background == AppBackground.CustomImage) {
            val softBitmap = cachedSoftBitmap
                ?: AppBackgroundManager.getSoftGlassBitmap(context, isNight, backgroundVersion)
                    .also { cachedSoftBitmap = it }
            if (softBitmap != null && !softBitmap.isRecycled) {
                drawScreenAlignedBackdrop(canvas, softBitmap)
            }
        }

        // 水晶玻璃内体 + 左上折射辉光 + 顶部弧面高光
        canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, bodyPaint)
        canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, ambientSpotPaint)
        canvas.drawRoundRect(domeRect, cornerRadiusPx * 0.72f, cornerRadiusPx * 0.72f, domeGlossPaint)
        canvas.restore()

        // 内部焦散折射光边
        val innerRadius = (cornerRadiusPx - density * 1.5f).coerceAtLeast(2f)
        canvas.drawRoundRect(innerRimRect, innerRadius, innerRadius, innerCausticPaint)

        // 外圈对角菲涅尔高光描边
        canvas.drawRoundRect(outerRimRect, cornerRadiusPx, cornerRadiusPx, outerRimPaint)
    }

    /**
     * 按宿主 View 在屏幕窗口中的坐标，将全屏 CenterCrop 的预模糊折射位图精准对齐到卡片内部。
     */
    private fun drawScreenAlignedBackdrop(canvas: Canvas, bitmap: Bitmap) {
        val rootView = hostView.rootView ?: return
        val screenWidth = rootView.width.toFloat()
        val screenHeight = rootView.height.toFloat()
        if (screenWidth <= 0f || screenHeight <= 0f) return

        hostView.getLocationInWindow(windowLocation)
        val bmpWidth = bitmap.width.toFloat()
        val bmpHeight = bitmap.height.toFloat()
        if (bmpWidth <= 0f || bmpHeight <= 0f) return

        val scale = max(screenWidth / bmpWidth, screenHeight / bmpHeight)
        val dx = (screenWidth - bmpWidth * scale) * 0.5f - windowLocation[0].toFloat()
        val dy = (screenHeight - bmpHeight * scale) * 0.5f - windowLocation[1].toFloat()

        bitmapMatrix.reset()
        bitmapMatrix.setScale(scale, scale)
        bitmapMatrix.postTranslate(dx, dy)
        canvas.drawBitmap(bitmap, bitmapMatrix, bitmapPaint)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        domeGlossPaint.alpha = alpha
        ambientSpotPaint.alpha = alpha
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
     * 宝石着色 iOS 液态玻璃 Drawable（用于首页运行中核心状态大卡与预览大卡）。
     */
    class JewelGlassDrawable(
        private val cornerRadiusPx: Float,
        private val startColor: Int,
        private val endColor: Int,
        private val isNight: Boolean,
        private val density: Float,
    ) : Drawable() {
        private val cardRect = RectF()
        private val domeRect = RectF()
        private val innerRect = RectF()
        private val outerRect = RectF()
        private val clipPath = Path()

        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = density * 1.0f
        }
        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = density * 1.25f
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()
            val w = (r - l).coerceAtLeast(1f)
            val h = (b - t).coerceAtLeast(1f)

            cardRect.set(l, t, r, b)
            val half = outerPaint.strokeWidth * 0.5f
            outerRect.set(l + half, t + half, r - half, b - half)
            val inset = density * 1.6f
            innerRect.set(l + inset, t + inset, r - inset, b - inset)
            domeRect.set(l + density * 6f, t + density * 1.4f, r - density * 6f, t + min(h * 0.45f, density * 38f))

            clipPath.reset()
            clipPath.addRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

            val topTint = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(startColor, Color.WHITE, 0.14f), if (isNight) 224 else 232)
            val endTint = ColorUtils.setAlphaComponent(endColor, if (isNight) 216 else 224)
            bodyPaint.shader = LinearGradient(l, t, r, b, topTint, endTint, Shader.TileMode.CLAMP)

            spotPaint.shader = RadialGradient(
                l + w * 0.22f,
                t + h * 0.18f,
                max(w * 0.56f, h * 0.85f),
                Color.argb(if (isNight) 58 else 82, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            domePaint.shader = LinearGradient(
                0f, domeRect.top, 0f, domeRect.bottom,
                Color.argb(if (isNight) 64 else 94, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            innerPaint.shader = LinearGradient(
                l, t, r, b,
                intArrayOf(Color.TRANSPARENT, Color.argb(46, 255, 255, 255), Color.argb(110, 255, 255, 255)),
                floatArrayOf(0f, 0.6f, 1f),
                Shader.TileMode.CLAMP
            )
            outerPaint.shader = LinearGradient(
                l, t, r, b,
                intArrayOf(Color.argb(190, 255, 255, 255), Color.argb(68, 255, 255, 255), Color.argb(152, 255, 255, 255)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, bodyPaint)
            canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, spotPaint)
            canvas.drawRoundRect(domeRect, cornerRadiusPx * 0.72f, cornerRadiusPx * 0.72f, domePaint)
            canvas.restore()

            val innerRadius = (cornerRadiusPx - density * 1.6f).coerceAtLeast(2f)
            canvas.drawRoundRect(innerRect, innerRadius, innerRadius, innerPaint)
            canvas.drawRoundRect(outerRect, cornerRadiusPx, cornerRadiusPx, outerPaint)
        }

        override fun setAlpha(alpha: Int) {
            bodyPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bodyPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        data class GlassPalette(
            val fillTop: Int,
            val fillMid: Int,
            val fillBottom: Int,
            val domeGlossTop: Int,
            val ambientSpot: Int,
            val causticMid: Int,
            val causticBottom: Int,
            val rimTop: Int,
            val rimMid: Int,
            val rimBottom: Int,
        )

        /**
         * 统一返回各背景与日夜模式下的 iOS 液态玻璃配色（清透水晶内体 + 弧面高光 + 双面菲涅尔反光边）。
         */
        fun resolveGlassPalette(background: AppBackground, isNight: Boolean): GlassPalette {
            return when (background) {
                AppBackground.PureMinimal -> if (isNight) {
                    // 纯黑 AMOLED 暗夜烟熏液态玻璃：保真纯黑 OLED 观感 + 细腻银白玻璃高光边缘
                    GlassPalette(
                        fillTop = Color.argb(232, 22, 29, 28),
                        fillMid = Color.argb(238, 14, 19, 19),
                        fillBottom = Color.argb(242, 18, 25, 24),
                        domeGlossTop = Color.argb(38, 255, 255, 255),
                        ambientSpot = Color.argb(28, 255, 255, 255),
                        causticMid = Color.argb(22, 160, 210, 200),
                        causticBottom = Color.argb(46, 255, 255, 255),
                        rimTop = Color.argb(112, 255, 255, 255),
                        rimMid = Color.argb(32, 180, 210, 205),
                        rimBottom = Color.argb(82, 255, 255, 255),
                    )
                } else {
                    GlassPalette(
                        fillTop = Color.argb(226, 250, 253, 252),
                        fillMid = Color.argb(214, 242, 247, 246),
                        fillBottom = Color.argb(228, 248, 251, 250),
                        domeGlossTop = Color.argb(180, 255, 255, 255),
                        ambientSpot = Color.argb(95, 255, 255, 255),
                        causticMid = Color.argb(42, 160, 195, 190),
                        causticBottom = Color.argb(140, 255, 255, 255),
                        rimTop = Color.argb(255, 255, 255, 255),
                        rimMid = Color.argb(126, 198, 214, 210),
                        rimBottom = Color.argb(220, 255, 255, 255),
                    )
                }
                AppBackground.WarmPeach -> if (isNight) {
                    GlassPalette(
                        fillTop = Color.argb(136, 62, 38, 29),
                        fillMid = Color.argb(104, 42, 25, 20),
                        fillBottom = Color.argb(132, 54, 33, 25),
                        domeGlossTop = Color.argb(60, 255, 244, 236),
                        ambientSpot = Color.argb(42, 255, 210, 184),
                        causticMid = Color.argb(48, 244, 146, 101),
                        causticBottom = Color.argb(66, 255, 238, 228),
                        rimTop = Color.argb(150, 255, 244, 236),
                        rimMid = Color.argb(44, 244, 146, 101),
                        rimBottom = Color.argb(114, 255, 230, 216),
                    )
                } else {
                    GlassPalette(
                        fillTop = Color.argb(154, 255, 251, 247),
                        fillMid = Color.argb(112, 255, 242, 233),
                        fillBottom = Color.argb(144, 255, 248, 242),
                        domeGlossTop = Color.argb(188, 255, 255, 255),
                        ambientSpot = Color.argb(118, 255, 255, 255),
                        causticMid = Color.argb(48, 223, 98, 50),
                        causticBottom = Color.argb(165, 255, 255, 255),
                        rimTop = Color.argb(255, 255, 255, 255),
                        rimMid = Color.argb(62, 236, 146, 104),
                        rimBottom = Color.argb(228, 255, 252, 248),
                    )
                }
                AppBackground.OceanBreeze -> if (isNight) {
                    GlassPalette(
                        fillTop = Color.argb(136, 25, 48, 72),
                        fillMid = Color.argb(104, 16, 32, 50),
                        fillBottom = Color.argb(132, 22, 42, 64),
                        domeGlossTop = Color.argb(60, 236, 248, 255),
                        ambientSpot = Color.argb(42, 125, 211, 252),
                        causticMid = Color.argb(50, 56, 189, 248),
                        causticBottom = Color.argb(66, 224, 242, 254),
                        rimTop = Color.argb(150, 240, 249, 255),
                        rimMid = Color.argb(44, 56, 189, 248),
                        rimBottom = Color.argb(114, 210, 238, 255),
                    )
                } else {
                    GlassPalette(
                        fillTop = Color.argb(154, 250, 254, 255),
                        fillMid = Color.argb(112, 236, 247, 255),
                        fillBottom = Color.argb(144, 246, 252, 255),
                        domeGlossTop = Color.argb(188, 255, 255, 255),
                        ambientSpot = Color.argb(118, 255, 255, 255),
                        causticMid = Color.argb(48, 2, 132, 199),
                        causticBottom = Color.argb(165, 255, 255, 255),
                        rimTop = Color.argb(255, 255, 255, 255),
                        rimMid = Color.argb(62, 56, 172, 235),
                        rimBottom = Color.argb(228, 248, 253, 255),
                    )
                }
                AppBackground.TwilightLavender -> if (isNight) {
                    GlassPalette(
                        fillTop = Color.argb(136, 48, 35, 76),
                        fillMid = Color.argb(104, 31, 22, 52),
                        fillBottom = Color.argb(132, 42, 30, 66),
                        domeGlossTop = Color.argb(60, 245, 240, 255),
                        ambientSpot = Color.argb(42, 196, 181, 253),
                        causticMid = Color.argb(52, 167, 139, 250),
                        causticBottom = Color.argb(66, 237, 233, 254),
                        rimTop = Color.argb(150, 248, 244, 255),
                        rimMid = Color.argb(46, 167, 139, 250),
                        rimBottom = Color.argb(114, 230, 220, 255),
                    )
                } else {
                    GlassPalette(
                        fillTop = Color.argb(154, 253, 250, 255),
                        fillMid = Color.argb(112, 244, 238, 255),
                        fillBottom = Color.argb(144, 250, 247, 255),
                        domeGlossTop = Color.argb(188, 255, 255, 255),
                        ambientSpot = Color.argb(118, 255, 255, 255),
                        causticMid = Color.argb(48, 124, 58, 237),
                        causticBottom = Color.argb(165, 255, 255, 255),
                        rimTop = Color.argb(255, 255, 255, 255),
                        rimMid = Color.argb(62, 162, 128, 244),
                        rimBottom = Color.argb(228, 252, 249, 255),
                    )
                }
                AppBackground.SoftPaper -> if (isNight) {
                    GlassPalette(
                        fillTop = Color.argb(150, 44, 39, 32),
                        fillMid = Color.argb(122, 31, 28, 23),
                        fillBottom = Color.argb(146, 39, 35, 29),
                        domeGlossTop = Color.argb(52, 255, 250, 240),
                        ambientSpot = Color.argb(34, 224, 202, 170),
                        causticMid = Color.argb(42, 200, 172, 133),
                        causticBottom = Color.argb(58, 255, 248, 236),
                        rimTop = Color.argb(136, 255, 250, 240),
                        rimMid = Color.argb(38, 200, 172, 133),
                        rimBottom = Color.argb(98, 245, 236, 220),
                    )
                } else {
                    GlassPalette(
                        fillTop = Color.argb(164, 255, 253, 248),
                        fillMid = Color.argb(128, 250, 245, 235),
                        fillBottom = Color.argb(156, 254, 250, 243),
                        domeGlossTop = Color.argb(182, 255, 255, 255),
                        ambientSpot = Color.argb(104, 255, 255, 255),
                        causticMid = Color.argb(44, 125, 100, 67),
                        causticBottom = Color.argb(156, 255, 255, 255),
                        rimTop = Color.argb(255, 255, 255, 255),
                        rimMid = Color.argb(66, 198, 180, 154),
                        rimBottom = Color.argb(220, 255, 252, 246),
                    )
                }
                AppBackground.CustomImage -> if (isNight) {
                    GlassPalette(
                        fillTop = Color.argb(132, 32, 42, 41),
                        fillMid = Color.argb(98, 18, 26, 26),
                        fillBottom = Color.argb(126, 26, 35, 34),
                        domeGlossTop = Color.argb(66, 255, 255, 255),
                        ambientSpot = Color.argb(46, 255, 255, 255),
                        causticMid = Color.argb(46, 255, 255, 255),
                        causticBottom = Color.argb(74, 255, 255, 255),
                        rimTop = Color.argb(164, 255, 255, 255),
                        rimMid = Color.argb(46, 255, 255, 255),
                        rimBottom = Color.argb(124, 255, 255, 255),
                    )
                } else {
                    GlassPalette(
                        fillTop = Color.argb(156, 255, 255, 255),
                        fillMid = Color.argb(114, 246, 250, 249),
                        fillBottom = Color.argb(146, 253, 255, 254),
                        domeGlossTop = Color.argb(196, 255, 255, 255),
                        ambientSpot = Color.argb(124, 255, 255, 255),
                        causticMid = Color.argb(42, 255, 255, 255),
                        causticBottom = Color.argb(176, 255, 255, 255),
                        rimTop = Color.argb(255, 255, 255, 255),
                        rimMid = Color.argb(64, 255, 255, 255),
                        rimBottom = Color.argb(236, 255, 255, 255),
                    )
                }
                else -> if (isNight) {
                    // 薄荷晨雾暗夜液态玻璃
                    GlassPalette(
                        fillTop = Color.argb(136, 24, 52, 48),
                        fillMid = Color.argb(104, 15, 35, 33),
                        fillBottom = Color.argb(132, 20, 45, 42),
                        domeGlossTop = Color.argb(60, 232, 255, 250),
                        ambientSpot = Color.argb(42, 94, 234, 212),
                        causticMid = Color.argb(50, 20, 184, 166),
                        causticBottom = Color.argb(66, 204, 251, 241),
                        rimTop = Color.argb(150, 236, 255, 250),
                        rimMid = Color.argb(44, 20, 184, 166),
                        rimBottom = Color.argb(114, 198, 248, 240),
                    )
                } else {
                    // 薄荷晨雾浅色液态玻璃
                    GlassPalette(
                        fillTop = Color.argb(154, 250, 255, 253),
                        fillMid = Color.argb(112, 235, 252, 247),
                        fillBottom = Color.argb(144, 246, 254, 251),
                        domeGlossTop = Color.argb(188, 255, 255, 255),
                        ambientSpot = Color.argb(118, 255, 255, 255),
                        causticMid = Color.argb(48, 13, 148, 136),
                        causticBottom = Color.argb(165, 255, 255, 255),
                        rimTop = Color.argb(255, 255, 255, 255),
                        rimMid = Color.argb(62, 56, 192, 174),
                        rimBottom = Color.argb(228, 248, 255, 253),
                    )
                }
            }
        }

        /**
         * 为 MaterialCardView 统一切换 iOS 液态玻璃样式或恢复原版纯色描边样式。
         */
        fun applyToMaterialCard(
            card: MaterialCardView,
            cornerRadiusPx: Float,
            background: AppBackground,
            isNight: Boolean,
            version: Long,
            defaultSurfaceColor: Int,
            defaultBorderColor: Int,
            defaultStrokeWidthPx: Int,
        ) {
            val contentChild = card.getChildAt(0)
            if (!background.isCustomVisual) {
                card.setCardBackgroundColor(defaultSurfaceColor)
                card.strokeColor = defaultBorderColor
                card.strokeWidth = defaultStrokeWidthPx
                contentChild?.background = null
                return
            }

            card.setCardBackgroundColor(Color.TRANSPARENT)
            card.strokeWidth = 0
            if (contentChild != null) {
                contentChild.background = SoftGlassDrawable(
                    hostView = contentChild,
                    cornerRadiusPx = cornerRadiusPx,
                    background = background,
                    isNight = isNight,
                    backgroundVersion = version,
                )
            }
        }
    }
}
