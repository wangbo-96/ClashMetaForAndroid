package com.github.kr328.clash.design.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 相册背景自定义裁剪视图：
 * 支持单指拖动定位、双指捏合缩放与双击放大复位，并自动限制边界避免裁出黑边。
 */
class ImageCropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {
    private val imageMatrix = Matrix()
    private val matrixValues = FloatArray(9)
    private val imageBounds = RectF()
    private val cropRect = RectF()
    private val maskPath = Path()
    private val framePath = Path()

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(156, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(225, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 1.5f
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(72, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 0.8f
    }

    private var sourceBitmap: Bitmap? = null
    private var minScale: Float = 1f
    private var maxScale: Float = 5f
    private var targetAspectRatio: Float = 9f / 19.5f
    private var cropTopInset: Float = 0f
    private var cropBottomInset: Float = 0f
    private val frameCornerRadius = resources.displayMetrics.density * 22f

    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private val lastTouch = PointF()
    private var isScaling: Boolean = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val bmp = sourceBitmap ?: return false
                if (bmp.isRecycled) return false

                val currentScale = getCurrentScale()
                var factor = detector.scaleFactor
                val targetScale = (currentScale * factor).coerceIn(minScale, maxScale)
                factor = targetScale / currentScale

                imageMatrix.postScale(factor, factor, detector.focusX, detector.focusY)
                clampImageMatrix()
                invalidate()
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val bmp = sourceBitmap ?: return false
                if (bmp.isRecycled) return false

                val currentScale = getCurrentScale()
                val targetScale = if (currentScale > minScale * 1.25f) {
                    minScale
                } else {
                    (minScale * 2.0f).coerceAtMost(maxScale)
                }
                val factor = targetScale / currentScale
                imageMatrix.postScale(factor, factor, e.x, e.y)
                clampImageMatrix()
                invalidate()
                return true
            }
        }
    )

    /**
     * 设置待裁剪的原图及目标宽高比（通常与当前设备屏幕比例一致）。
     */
    fun setSourceBitmap(bitmap: Bitmap?, aspectRatio: Float) {
        sourceBitmap = bitmap
        if (aspectRatio > 0.1f) {
            targetAspectRatio = aspectRatio
        }
        updateCropRectAndResetMatrix()
        invalidate()
    }

    /**
     * 更新裁剪框避让顶部栏与底部按钮栏的内边距，避免操作区遮挡取景画面。
     */
    fun setCropInsets(topPx: Float, bottomPx: Float) {
        if (cropTopInset == topPx && cropBottomInset == bottomPx) return
        cropTopInset = topPx
        cropBottomInset = bottomPx
        updateCropRectAndResetMatrix()
        invalidate()
    }

    /**
     * 按当前用户拖动与缩放后的取景位置，导出精准裁剪的高清位图。
     */
    fun renderCroppedBitmap(maxEdge: Int = 1440): Bitmap? {
        val bmp = sourceBitmap ?: return null
        if (bmp.isRecycled || cropRect.width() <= 1f || cropRect.height() <= 1f) {
            return null
        }

        val cropW = cropRect.width()
        val cropH = cropRect.height()
        val longest = max(cropW, cropH)
        val outputScale = maxEdge.toFloat() / longest
        val outW = (cropW * outputScale).roundToInt().coerceAtLeast(1)
        val outH = (cropH * outputScale).roundToInt().coerceAtLeast(1)

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val outputMatrix = Matrix(imageMatrix)
        outputMatrix.postTranslate(-cropRect.left, -cropRect.top)
        outputMatrix.postScale(outputScale, outputScale)

        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(bmp, outputMatrix, bitmapPaint)
        return result
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateCropRectAndResetMatrix()
    }

    private fun updateCropRectAndResetMatrix() {
        if (width <= 0 || height <= 0) return

        val density = resources.displayMetrics.density
        val horizontalMargin = density * 24f
        val verticalPadding = density * 16f

        val availWidth = (width - horizontalMargin * 2f).coerceAtLeast(density * 120f)
        val availHeight = (height - cropTopInset - cropBottomInset - verticalPadding * 2f)
            .coerceAtLeast(density * 160f)

        val frameWidth: Float
        val frameHeight: Float
        if (availWidth / availHeight > targetAspectRatio) {
            frameHeight = availHeight
            frameWidth = frameHeight * targetAspectRatio
        } else {
            frameWidth = availWidth
            frameHeight = frameWidth / targetAspectRatio
        }

        val left = (width - frameWidth) * 0.5f
        val top = cropTopInset + verticalPadding + (availHeight - frameHeight) * 0.5f
        cropRect.set(left, top, left + frameWidth, top + frameHeight)

        framePath.reset()
        framePath.addRoundRect(cropRect, frameCornerRadius, frameCornerRadius, Path.Direction.CW)

        maskPath.reset()
        maskPath.fillType = Path.FillType.EVEN_ODD
        maskPath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        maskPath.addRoundRect(cropRect, frameCornerRadius, frameCornerRadius, Path.Direction.CW)

        resetImageToFillCrop()
    }

    private fun resetImageToFillCrop() {
        val bmp = sourceBitmap ?: return
        if (bmp.isRecycled || cropRect.width() <= 0f || cropRect.height() <= 0f) return

        val bmpW = bmp.width.toFloat()
        val bmpH = bmp.height.toFloat()
        if (bmpW <= 0f || bmpH <= 0f) return

        minScale = max(cropRect.width() / bmpW, cropRect.height() / bmpH)
        maxScale = (minScale * 5f).coerceAtLeast(minScale + 1f)

        val dx = cropRect.centerX() - bmpW * minScale * 0.5f
        val dy = cropRect.centerY() - bmpH * minScale * 0.5f

        imageMatrix.reset()
        imageMatrix.setScale(minScale, minScale)
        imageMatrix.postTranslate(dx, dy)
        clampImageMatrix()
    }

    private fun getCurrentScale(): Float {
        imageMatrix.getValues(matrixValues)
        return matrixValues[Matrix.MSCALE_X].coerceAtLeast(0.0001f)
    }

    /**
     * 约束图片平移边界，确保裁剪框四周始终被图片完整覆盖，绝不留黑边。
     */
    private fun clampImageMatrix() {
        val bmp = sourceBitmap ?: return
        if (bmp.isRecycled || cropRect.isEmpty) return

        val currentScale = getCurrentScale()
        if (currentScale < minScale) {
            val fix = minScale / currentScale
            imageMatrix.postScale(fix, fix, cropRect.centerX(), cropRect.centerY())
        }

        imageBounds.set(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
        imageMatrix.mapRect(imageBounds)

        var dx = 0f
        var dy = 0f
        if (imageBounds.left > cropRect.left) {
            dx = cropRect.left - imageBounds.left
        } else if (imageBounds.right < cropRect.right) {
            dx = cropRect.right - imageBounds.right
        }
        if (imageBounds.top > cropRect.top) {
            dy = cropRect.top - imageBounds.top
        } else if (imageBounds.bottom < cropRect.bottom) {
            dy = cropRect.bottom - imageBounds.bottom
        }

        if (dx != 0f || dy != 0f) {
            imageMatrix.postTranslate(dx, dy)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sourceBitmap == null) return false

        gestureDetector.onTouchEvent(event)
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastTouch.set(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isScaling && activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    val pointerIndex = event.findPointerIndex(activePointerId)
                    if (pointerIndex >= 0) {
                        val x = event.getX(pointerIndex)
                        val y = event.getY(pointerIndex)
                        imageMatrix.postTranslate(x - lastTouch.x, y - lastTouch.y)
                        clampImageMatrix()
                        lastTouch.set(x, y)
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val pointerIndex = event.actionIndex
                val pointerId = event.getPointerId(pointerIndex)
                if (pointerId == activePointerId) {
                    val newIndex = if (pointerIndex == 0) 1 else 0
                    if (newIndex < event.pointerCount) {
                        activePointerId = event.getPointerId(newIndex)
                        lastTouch.set(event.getX(newIndex), event.getY(newIndex))
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                isScaling = false
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        canvas.drawColor(Color.parseColor("#0B0E0E"))

        val bmp = sourceBitmap
        if (bmp != null && !bmp.isRecycled) {
            canvas.drawBitmap(bmp, imageMatrix, bitmapPaint)
        }

        if (cropRect.isEmpty) return

        // 裁剪框外铺暗色蒙版，突出将要显示的屏幕画面区域
        canvas.drawPath(maskPath, maskPaint)

        // 裁剪框内部柔和三分构图参考线
        canvas.save()
        canvas.clipPath(framePath)
        val thirdW = cropRect.width() / 3f
        val thirdH = cropRect.height() / 3f
        canvas.drawLine(cropRect.left + thirdW, cropRect.top, cropRect.left + thirdW, cropRect.bottom, gridPaint)
        canvas.drawLine(cropRect.left + thirdW * 2f, cropRect.top, cropRect.left + thirdW * 2f, cropRect.bottom, gridPaint)
        canvas.drawLine(cropRect.left, cropRect.top + thirdH, cropRect.right, cropRect.top + thirdH, gridPaint)
        canvas.drawLine(cropRect.left, cropRect.top + thirdH * 2f, cropRect.right, cropRect.top + thirdH * 2f, gridPaint)
        canvas.restore()

        // 柔和白色圆角取景框描边
        canvas.drawPath(framePath, framePaint)
    }
}
