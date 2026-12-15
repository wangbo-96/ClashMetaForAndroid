package com.github.kr328.clash.design.compose.screen.background

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.glass.buildIosContinuousRoundedRectPath
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 纯 Compose 背景裁剪交互与矩阵状态控制器（1:1 精确移植自 `ImageCropView`）：
 * - 维护源图位图、屏幕比例圆角裁剪框、缩放上下限及零黑边约束矩阵；
 * - 同一份 `android.graphics.Matrix` 同时驱动 120Hz Canvas 渲染与 `renderCroppedBitmap` 高清导出。
 */
@Stable
class ImageCropState {
    var sourceBitmap: Bitmap? by mutableStateOf(null)
        private set

    var matrixRevision: Int by mutableIntStateOf(0)
        private set

    internal val imageMatrix = Matrix()
    internal val cropRect = RectF()
    internal val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val matrixValues = FloatArray(9)
    private val imageBounds = RectF()

    private var minScale: Float = 1f
    private var maxScale: Float = 5f
    private var targetAspectRatio: Float = 9f / 19.5f
    private var viewportWidth: Float = 0f
    private var viewportHeight: Float = 0f
    private var cropTopInset: Float = 0f
    private var cropBottomInset: Float = 0f
    private var density: Float = 1f

    /**
     * 设置待裁剪的原图及目标宽高比（通常为当前设备屏幕宽高比）。
     */
    fun setSourceBitmap(bitmap: Bitmap?, aspectRatio: Float) {
        sourceBitmap = bitmap
        if (aspectRatio > 0.1f) {
            targetAspectRatio = aspectRatio
        }
        updateCropRectAndResetMatrix()
    }

    /**
     * 更新裁剪画布实际像素尺寸与屏幕密度。
     */
    fun updateViewport(width: Float, height: Float, density: Float) {
        if (width <= 0f || height <= 0f) return
        if (abs(viewportWidth - width) <= 0.5f &&
            abs(viewportHeight - height) <= 0.5f &&
            abs(this.density - density) <= 0.01f
        ) {
            return
        }
        viewportWidth = width
        viewportHeight = height
        this.density = density.coerceAtLeast(0.5f)
        updateCropRectAndResetMatrix()
    }

    /**
     * 更新顶部返回栏与底部操作栏的避让高度（像素），忽略亚像素抖动避免误重置用户构图。
     */
    fun updateInsets(topPx: Float, bottomPx: Float) {
        if (abs(cropTopInset - topPx) <= 1f && abs(cropBottomInset - bottomPx) <= 1f) {
            return
        }
        cropTopInset = topPx.coerceAtLeast(0f)
        cropBottomInset = bottomPx.coerceAtLeast(0f)
        updateCropRectAndResetMatrix()
    }

    /**
     * 响应单指拖动与双指绕质心捏合缩放，并立即执行零黑边边界钳制。
     */
    fun onTransform(centroid: Offset, pan: Offset, zoom: Float) {
        val bmp = sourceBitmap ?: return
        if (bmp.isRecycled || cropRect.isEmpty) return

        // 先沿质心位移平移，再绕当前质心缩放，确保手指下方的图像像素零漂移
        if (pan.x != 0f || pan.y != 0f) {
            imageMatrix.postTranslate(pan.x, pan.y)
        }
        if (zoom != 1f && zoom.isFinite() && zoom > 0f) {
            val currentScale = getCurrentScale()
            val targetScale = (currentScale * zoom).coerceIn(minScale, maxScale)
            val factor = targetScale / currentScale
            imageMatrix.postScale(factor, factor, centroid.x, centroid.y)
        }
        clampImageMatrix()
        matrixRevision++
    }

    /**
     * 双击在最小铺满倍率与 2 倍局部放大之间切换。
     */
    fun onDoubleTap(tapOffset: Offset) {
        val bmp = sourceBitmap ?: return
        if (bmp.isRecycled || cropRect.isEmpty) return

        val currentScale = getCurrentScale()
        val targetScale = if (currentScale > minScale * 1.25f) {
            minScale
        } else {
            (minScale * 2.0f).coerceAtMost(maxScale)
        }
        val factor = targetScale / currentScale
        imageMatrix.postScale(factor, factor, tapOffset.x, tapOffset.y)
        clampImageMatrix()
        matrixRevision++
    }

    /**
     * 按当前用户拖动与缩放后的取景位置，导出精准裁剪的高清位图（最长边不超过 [maxEdge]）。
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
        val canvas = AndroidCanvas(result)
        val outputMatrix = Matrix(imageMatrix)
        outputMatrix.postTranslate(-cropRect.left, -cropRect.top)
        outputMatrix.postScale(outputScale, outputScale)

        canvas.drawColor(AndroidColor.BLACK)
        canvas.drawBitmap(bmp, outputMatrix, bitmapPaint)
        return result
    }

    private fun updateCropRectAndResetMatrix() {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return

        val horizontalMargin = density * 24f
        val verticalPadding = density * 16f

        val availWidth = (viewportWidth - horizontalMargin * 2f).coerceAtLeast(density * 120f)
        val availHeight = (viewportHeight - cropTopInset - cropBottomInset - verticalPadding * 2f)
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

        val left = (viewportWidth - frameWidth) * 0.5f
        val top = cropTopInset + verticalPadding + (availHeight - frameHeight) * 0.5f
        cropRect.set(left, top, left + frameWidth, top + frameHeight)

        resetImageToFillCrop()
        matrixRevision++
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
     * 约束图片平移与缩放边界，确保裁剪框四周始终被图片完整覆盖，绝不留黑边。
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
}

@Composable
fun rememberImageCropState(): ImageCropState = remember { ImageCropState() }

/**
 * 纯 Compose 全屏背景裁剪画布：
 * - 固定不透明 `#0B0E0E` 底色；
 * - 支持单指拖动、双指绕质心捏合缩放与双击放大复位；
 * - 绘制 `#9C000000` 奇偶遮罩、圆角裁剪区内部三分构图参考线与 `#E1FFFFFF` 1.5dp 取景框描边。
 */
@Composable
fun ImageCropCanvas(
    state: ImageCropState,
    modifier: Modifier = Modifier,
    gesturesEnabled: Boolean = true,
) {
    val density = LocalDensity.current
    val framePath = remember { Path() }
    val maskPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                state.updateViewport(
                    width = size.width.toFloat(),
                    height = size.height.toFloat(),
                    density = density.density,
                )
            }
            .pointerInput(state, gesturesEnabled) {
                if (!gesturesEnabled) return@pointerInput
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        state.onDoubleTap(tapOffset)
                    },
                )
            }
            .pointerInput(state, gesturesEnabled) {
                if (!gesturesEnabled) return@pointerInput
                detectTransformGestures(panZoomLock = false) { centroid, pan, zoom, _ ->
                    state.onTransform(centroid = centroid, pan = pan, zoom = zoom)
                }
            },
    ) {
        // 订阅矩阵版本号与源图状态，确保手势驱动每帧即时重绘
        if (state.matrixRevision < 0) return@Canvas
        val bmp = state.sourceBitmap

        drawRect(color = CropCanvasBackground)

        if (bmp != null && !bmp.isRecycled) {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawBitmap(bmp, state.imageMatrix, state.bitmapPaint)
            }
        }

        val rect = state.cropRect
        if (rect.isEmpty) return@Canvas

        val cornerRadiusPx = 22.dp.toPx()

        // iOS 连续曲率取景框路径（同时用于外部奇偶暗色蒙版、三分线裁剪与白边绘制）
        buildIosContinuousRoundedRectPath(
            outPath = framePath,
            left = rect.left,
            top = rect.top,
            right = rect.right,
            bottom = rect.bottom,
            topLeftRadius = cornerRadiusPx,
        )

        maskPath.reset()
        maskPath.fillType = PathFillType.EvenOdd
        maskPath.addRect(Rect(0f, 0f, size.width, size.height))
        maskPath.addPath(framePath)
        drawPath(path = maskPath, color = CropScrimColor)

        clipPath(framePath) {
            val thirdW = rect.width() / 3f
            val thirdH = rect.height() / 3f
            val gridStroke = 0.8.dp.toPx()

            drawLine(
                color = CropGridColor,
                start = Offset(rect.left + thirdW, rect.top),
                end = Offset(rect.left + thirdW, rect.bottom),
                strokeWidth = gridStroke,
            )
            drawLine(
                color = CropGridColor,
                start = Offset(rect.left + thirdW * 2f, rect.top),
                end = Offset(rect.left + thirdW * 2f, rect.bottom),
                strokeWidth = gridStroke,
            )
            drawLine(
                color = CropGridColor,
                start = Offset(rect.left, rect.top + thirdH),
                end = Offset(rect.right, rect.top + thirdH),
                strokeWidth = gridStroke,
            )
            drawLine(
                color = CropGridColor,
                start = Offset(rect.left, rect.top + thirdH * 2f),
                end = Offset(rect.right, rect.top + thirdH * 2f),
                strokeWidth = gridStroke,
            )
        }

        drawPath(
            path = framePath,
            color = CropFrameStrokeColor,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}

internal val CropCanvasBackground = Color(0xFF0B0E0E)
private val CropScrimColor = Color(0x9C000000)
private val CropGridColor = Color(0x48FFFFFF)
private val CropFrameStrokeColor = Color(0xE1FFFFFF)
