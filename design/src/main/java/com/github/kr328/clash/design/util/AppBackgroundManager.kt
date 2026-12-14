package com.github.kr328.clash.design.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.github.kr328.clash.design.model.AppAccent
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 全局背景管理器：负责相册图片的私有目录存储、裁剪保存、柔光模糊位图缓存以及跨页面即时通知。
 */
object AppBackgroundManager {
    private const val BACKGROUND_DIR_NAME = "backgrounds"
    private const val CUSTOM_IMAGE_FILE_NAME = "custom_background.jpg"
    private const val MAX_SAVED_IMAGE_EDGE = 1440
    private const val SOFT_GLASS_BITMAP_MAX_EDGE = 280
    private const val SOFT_GLASS_BLUR_RADIUS = 18

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val cacheLock = Any()

    // 内存缓存：按自定义图片版本号与日夜状态复用，避免页面切换重复解码或闪烁
    private var cachedRawVersion: Long = Long.MIN_VALUE
    private var cachedRawBitmap: Bitmap? = null

    private var cachedSoftVersion: Long = Long.MIN_VALUE
    private var cachedSoftIsNight: Boolean = false
    private var cachedSoftBitmap: Bitmap? = null

    /**
     * 依据用户暗黑模式配置与系统当前配置，判断页面实际应渲染为浅色还是暗黑风格。
     */
    fun isNightTheme(context: Context, uiStore: UiStore = UiStore(context)): Boolean {
        return when (uiStore.darkMode) {
            DarkMode.Auto -> {
                (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }
            DarkMode.ForceLight -> false
            DarkMode.ForceDark -> true
        }
    }

    /**
     * 获取当前真正生效的背景类型；若用户选择了相册图片但本地文件丢失，自动回退到默认背景。
     */
    fun getEffectiveBackground(context: Context, uiStore: UiStore = UiStore(context)): AppBackground {
        val selected = uiStore.appBackground
        if (selected == AppBackground.CustomImage && !hasCustomImage(context)) {
            return AppBackground.Default
        }
        return selected
    }

    /**
     * 根据当前生效的背景返回对应的莫奈同色系主题色：
     * 内置预设直接映射专属配色，相册图片使用裁剪保存时自动提取出的主色调。
     */
    fun getEffectiveAccent(context: Context, uiStore: UiStore = UiStore(context)): AppAccent {
        return when (getEffectiveBackground(context, uiStore)) {
            AppBackground.Default,
            AppBackground.MintMist,
            AppBackground.PureMinimal -> AppAccent.Mint
            AppBackground.OceanBreeze -> AppAccent.Ocean
            AppBackground.TwilightLavender -> AppAccent.Lavender
            AppBackground.WarmPeach -> AppAccent.Peach
            AppBackground.SoftPaper -> AppAccent.Sage
            AppBackground.CustomImage -> uiStore.customImageAccent
        }
    }

    /**
     * 对用户裁剪保存的相册图片进行轻量 HSV 主色相采样，自动匹配最和谐的 AppAccent 主题强调色。
     */
    fun extractAccentFromBitmap(bitmap: Bitmap): AppAccent {
        val sampleW = 48
        val sampleH = 48
        val thumb = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        try {
            val pixels = IntArray(sampleW * sampleH)
            thumb.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)

            val hsv = FloatArray(3)
            var weightMint = 0f
            var weightOcean = 0f
            var weightLavender = 0f
            var weightPeach = 0f
            var weightRose = 0f
            var weightSage = 0f
            var chromaticWeightTotal = 0f

            for (pixel in pixels) {
                Color.colorToHSV(pixel, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]

                // 过滤极暗与过曝纯白区域，重点依据中亮有色彩的画面主色投票
                if (value < 0.14f || value > 0.97f || sat < 0.15f) {
                    continue
                }
                val weight = sat * (0.4f + 0.6f * value)
                chromaticWeightTotal += weight

                when {
                    hue < 36f -> weightPeach += weight
                    hue < 68f -> {
                        if (sat < 0.42f) weightSage += weight else weightPeach += weight
                    }
                    hue < 185f -> weightMint += weight
                    hue < 248f -> weightOcean += weight
                    hue < 305f -> weightLavender += weight
                    hue < 348f -> weightRose += weight
                    else -> weightPeach += weight
                }
            }

            // 黑白或极低饱和照片自动匹配极简石墨主题色
            if (chromaticWeightTotal < 18f) {
                return AppAccent.Slate
            }

            val candidates = listOf(
                AppAccent.Mint to weightMint,
                AppAccent.Ocean to weightOcean,
                AppAccent.Lavender to weightLavender,
                AppAccent.Peach to weightPeach,
                AppAccent.Rose to weightRose,
                AppAccent.Sage to weightSage,
            )
            return candidates.maxByOrNull { it.second }?.first ?: AppAccent.Mint
        } finally {
            if (thumb !== bitmap) {
                thumb.recycle()
            }
        }
    }

    /**
     * 返回私有目录中保存的自定义背景图文件对象。
     */
    fun getCustomImageFile(context: Context): File {
        val dir = File(context.filesDir, BACKGROUND_DIR_NAME)
        return File(dir, CUSTOM_IMAGE_FILE_NAME)
    }

    /**
     * 判断私有目录中是否已经存在保存好的相册背景图。
     */
    fun hasCustomImage(context: Context): Boolean {
        val file = getCustomImageFile(context)
        return file.isFile && file.length() > 0L
    }

    /**
     * 注册全局背景变化监听，用于所有已打开页面即时刷新背景与柔光玻璃卡片。
     */
    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    /**
     * 注销全局背景变化监听，避免 Activity 销毁后发生内存泄漏。
     */
    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /**
     * 切换背景预设（或切回已保存的相册图片）并立即广播给全部已创建页面。
     */
    fun selectBackground(context: Context, background: AppBackground) {
        val uiStore = UiStore(context)
        uiStore.appBackground = background
        notifyBackgroundChanged()
    }

    /**
     * 读取用户从相册选中的原始图片用于裁剪页展示，自动处理大尺寸下采样与 EXIF 旋转方向。
     */
    fun decodeSourceImageForCrop(
        context: Context,
        uri: Uri,
        maxEdge: Int = 2048,
    ): Bitmap? {
        val tempFile = File.createTempFile("bg_pick_", ".tmp", context.cacheDir)
        try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
            if (!copied || tempFile.length() <= 0L) {
                return null
            }

            // 先只解码宽高计算安全缩放倍率，避免高像素照片直接解码引发内存溢出
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOptions)
            val srcWidth = boundsOptions.outWidth
            val srcHeight = boundsOptions.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) {
                return null
            }

            var sampleSize = 1
            val longest = max(srcWidth, srcHeight)
            while (longest / sampleSize > maxEdge * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOptions)
                ?: return null

            val oriented = applyExifOrientation(decoded, tempFile.absolutePath)
            if (oriented !== decoded) {
                decoded.recycle()
            }

            // 若下采样后仍明显超过目标最大边，再做一次精准等比缩放，减轻裁剪手势绘制压力
            val currentMax = max(oriented.width, oriented.height)
            if (currentMax <= maxEdge) {
                return oriented
            }
            val scale = maxEdge.toFloat() / currentMax.toFloat()
            val targetWidth = (oriented.width * scale).roundToInt().coerceAtLeast(1)
            val targetHeight = (oriented.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, targetWidth, targetHeight, true)
            if (scaled !== oriented) {
                oriented.recycle()
            }
            return scaled
        } catch (_: Throwable) {
            return null
        } finally {
            tempFile.delete()
        }
    }

    /**
     * 将裁剪完成的自定义背景保存到应用私有目录，更新版本号并通知全应用立即生效。
     */
    fun saveCustomBackground(context: Context, croppedBitmap: Bitmap): Boolean {
        val targetFile = getCustomImageFile(context)
        val parentDir = targetFile.parentFile ?: return false
        if (!parentDir.exists() && !parentDir.mkdirs()) {
            return false
        }

        // 控制落盘图片最大分辨率，在高清观感与低内存占用之间取得平衡
        val currentMax = max(croppedBitmap.width, croppedBitmap.height)
        val bitmapToSave = if (currentMax > MAX_SAVED_IMAGE_EDGE) {
            val scale = MAX_SAVED_IMAGE_EDGE.toFloat() / currentMax.toFloat()
            val targetW = (croppedBitmap.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (croppedBitmap.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(croppedBitmap, targetW, targetH, true)
        } else {
            croppedBitmap
        }

        val tempFile = File(parentDir, "$CUSTOM_IMAGE_FILE_NAME.tmp")
        try {
            FileOutputStream(tempFile).use { output ->
                val ok = bitmapToSave.compress(Bitmap.CompressFormat.JPEG, 92, output)
                output.flush()
                if (!ok) {
                    tempFile.delete()
                    return false
                }
            }

            if (targetFile.exists() && !targetFile.delete()) {
                tempFile.delete()
                return false
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.delete()
                return false
            }

            val newVersion = System.currentTimeMillis()
            val extractedAccent = extractAccentFromBitmap(bitmapToSave)
            val uiStore = UiStore(context)
            uiStore.customImageAccent = extractedAccent
            uiStore.appBackgroundVersion = newVersion
            uiStore.appBackground = AppBackground.CustomImage

            invalidateCache()
            notifyBackgroundChanged()
            return true
        } catch (_: Throwable) {
            tempFile.delete()
            return false
        } finally {
            if (bitmapToSave !== croppedBitmap) {
                bitmapToSave.recycle()
            }
        }
    }

    /**
     * 读取或返回缓存中的清晰自定义背景图；不存在或解码失败时返回 null。
     */
    fun getRawCustomBitmap(
        context: Context,
        version: Long = UiStore(context).appBackgroundVersion,
    ): Bitmap? {
        synchronized(cacheLock) {
            val cached = cachedRawBitmap
            if (cached != null && !cached.isRecycled && cachedRawVersion == version) {
                return cached
            }

            val file = getCustomImageFile(context)
            if (!file.isFile || file.length() <= 0L) {
                cachedRawBitmap = null
                cachedRawVersion = version
                return null
            }

            val decoded = try {
                BitmapFactory.decodeFile(file.absolutePath)
            } catch (_: Throwable) {
                null
            }

            cachedRawBitmap = decoded
            cachedRawVersion = version
            return decoded
        }
    }

    /**
     * 读取或生成缓存中的“澎湃OS 柔光玻璃”预模糊背景图（低分辨高斯柔和 + 微提亮增饱和）。
     */
    fun getSoftGlassBitmap(
        context: Context,
        isNight: Boolean,
        version: Long = UiStore(context).appBackgroundVersion,
    ): Bitmap? {
        synchronized(cacheLock) {
            val cached = cachedSoftBitmap
            if (cached != null &&
                !cached.isRecycled &&
                cachedSoftVersion == version &&
                cachedSoftIsNight == isNight
            ) {
                return cached
            }

            val raw = getRawCustomBitmap(context, version) ?: return null
            val soft = buildSoftGlassBitmap(raw, isNight)
            cachedSoftBitmap = soft
            cachedSoftVersion = version
            cachedSoftIsNight = isNight
            return soft
        }
    }

    /**
     * 为当前页面构建全屏背景 Drawable。
     *
     * @param frostedForTextPage true 表示无卡片的二级纯文字页，会自动使用柔和磨砂背景底膜保证阅读清晰；
     *                           false 表示以卡片为主的页面（如主壳 4 页签与背景设置页），底层呈现清晰背景。
     */
    fun createBackdropDrawable(
        context: Context,
        background: AppBackground,
        isNight: Boolean,
        frostedForTextPage: Boolean,
        version: Long = UiStore(context).appBackgroundVersion,
    ): Drawable? {
        if (background == AppBackground.Default) {
            return null
        }

        if (background == AppBackground.CustomImage) {
            val bitmap = if (frostedForTextPage) {
                getSoftGlassBitmap(context, isNight, version) ?: getRawCustomBitmap(context, version)
            } else {
                getRawCustomBitmap(context, version)
            }
            if (bitmap == null) {
                return null
            }

            // 浅色模式自动叠柔白薄纱配深色文字，暗黑模式自动叠柔暗薄纱配浅色文字；
            // 二级纯文字页适当加厚柔光底膜，保证密集列表字迹锐利不费眼。
            val veilColor = when {
                frostedForTextPage && isNight -> Color.argb(182, 12, 18, 17)
                frostedForTextPage && !isNight -> Color.argb(176, 246, 250, 249)
                isNight -> Color.argb(92, 10, 16, 15)
                else -> Color.argb(58, 250, 252, 251)
            }
            return CustomPhotoBackdropDrawable(bitmap, veilColor)
        }

        val colors = background.paletteColors(isNight)
        if (colors.isEmpty()) {
            return null
        }

        return PresetBackdropDrawable(
            colors = colors,
            background = background,
            isNight = isNight,
            frostedForTextPage = frostedForTextPage,
        )
    }

    /**
     * 对任意 ARGB 位图执行纯 Kotlin 实现的快速 StackBlur（无第三方依赖、全版本兼容）。
     */
    fun stackBlur(source: Bitmap, radius: Int): Bitmap {
        val safeRadius = radius.coerceIn(1, 40)
        val width = source.width
        val height = source.height
        val output = if (source.config == Bitmap.Config.ARGB_8888 && source.isMutable) {
            source.copy(Bitmap.Config.ARGB_8888, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }
        if (width <= 1 || height <= 1) {
            return output
        }

        val pixels = IntArray(width * height)
        output.getPixels(pixels, 0, width, 0, 0, width, height)

        val wm = width - 1
        val hm = height - 1
        val wh = width * height
        val div = safeRadius + safeRadius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vMin = IntArray(max(width, height))

        var divSum = (div + 1) shr 1
        divSum *= divSum
        val dv = IntArray(256 * divSum)
        for (i in dv.indices) {
            dv[i] = i / divSum
        }

        val stack = Array(div) { IntArray(3) }
        val r1 = safeRadius + 1

        var yw = 0
        var yi = 0

        // 横向扫描模糊
        for (y in 0 until height) {
            var rInSum = 0
            var gInSum = 0
            var bInSum = 0
            var rOutSum = 0
            var gOutSum = 0
            var bOutSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -safeRadius..safeRadius) {
                val p = pixels[yi + min(wm, max(i, 0))]
                val sir = stack[i + safeRadius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                val rbs = r1 - abs(i)
                rSum += sir[0] * rbs
                gSum += sir[1] * rbs
                bSum += sir[2] * rbs
                if (i > 0) {
                    rInSum += sir[0]
                    gInSum += sir[1]
                    bInSum += sir[2]
                } else {
                    rOutSum += sir[0]
                    gOutSum += sir[1]
                    bOutSum += sir[2]
                }
            }

            var stackPointer = safeRadius
            for (x in 0 until width) {
                r[yi] = dv[rSum]
                g[yi] = dv[gSum]
                b[yi] = dv[bSum]

                rSum -= rOutSum
                gSum -= gOutSum
                bSum -= bOutSum

                val stackStart = stackPointer - safeRadius + div
                val sir = stack[stackStart % div]

                rOutSum -= sir[0]
                gOutSum -= sir[1]
                bOutSum -= sir[2]

                if (y == 0) {
                    vMin[x] = min(x + safeRadius + 1, wm)
                }
                val p = pixels[yw + vMin[x]]

                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff

                rInSum += sir[0]
                gInSum += sir[1]
                bInSum += sir[2]

                rSum += rInSum
                gSum += gInSum
                bSum += bInSum

                stackPointer = (stackPointer + 1) % div
                val nextSir = stack[stackPointer]

                rOutSum += nextSir[0]
                gOutSum += nextSir[1]
                bOutSum += nextSir[2]

                rInSum -= nextSir[0]
                gInSum -= nextSir[1]
                bInSum -= nextSir[2]

                yi++
            }
            yw += width
        }

        // 纵向扫描模糊
        for (x in 0 until width) {
            var rInSum = 0
            var gInSum = 0
            var bInSum = 0
            var rOutSum = 0
            var gOutSum = 0
            var bOutSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0

            var yp = -safeRadius * width
            for (i in -safeRadius..safeRadius) {
                yi = max(0, yp) + x
                val sir = stack[i + safeRadius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                val rbs = r1 - abs(i)
                rSum += r[yi] * rbs
                gSum += g[yi] * rbs
                bSum += b[yi] * rbs
                if (i > 0) {
                    rInSum += sir[0]
                    gInSum += sir[1]
                    bInSum += sir[2]
                } else {
                    rOutSum += sir[0]
                    gOutSum += sir[1]
                    bOutSum += sir[2]
                }
                if (i < hm) {
                    yp += width
                }
            }

            yi = x
            var stackPointer = safeRadius
            for (y in 0 until height) {
                pixels[yi] = (0xff000000.toInt()) or
                    (dv[rSum] shl 16) or
                    (dv[gSum] shl 8) or
                    dv[bSum]

                rSum -= rOutSum
                gSum -= gOutSum
                bSum -= bOutSum

                val stackStart = stackPointer - safeRadius + div
                val sir = stack[stackStart % div]

                rOutSum -= sir[0]
                gOutSum -= sir[1]
                bOutSum -= sir[2]

                if (x == 0) {
                    vMin[y] = min(y + r1, hm) * width
                }
                val p = x + vMin[y]

                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]

                rInSum += sir[0]
                gInSum += sir[1]
                bInSum += sir[2]

                rSum += rInSum
                gSum += gInSum
                bSum += bInSum

                stackPointer = (stackPointer + 1) % div
                val nextSir = stack[stackPointer]

                rOutSum += nextSir[0]
                gOutSum += nextSir[1]
                bOutSum += nextSir[2]

                rInSum -= nextSir[0]
                gInSum -= nextSir[1]
                bInSum -= nextSir[2]

                yi += width
            }
        }

        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * 将原始背景图缩放并做柔光模糊与轻微增艳，模拟澎湃OS 卡片背后的柔光通透色韵。
     */
    private fun buildSoftGlassBitmap(raw: Bitmap, isNight: Boolean): Bitmap {
        val longest = max(raw.width, raw.height).coerceAtLeast(1)
        val scale = (SOFT_GLASS_BITMAP_MAX_EDGE.toFloat() / longest.toFloat()).coerceAtMost(1f)
        val targetW = (raw.width * scale).roundToInt().coerceAtLeast(16)
        val targetH = (raw.height * scale).roundToInt().coerceAtLeast(16)
        val downscaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)

        val blurred = stackBlur(downscaled, SOFT_GLASS_BLUR_RADIUS)
        if (downscaled !== raw) {
            downscaled.recycle()
        }

        // 在模糊后的底图上轻微提高饱和度与柔和亮度，避免磨砂玻璃显得发灰发闷
        val enhanced = Bitmap.createBitmap(blurred.width, blurred.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(enhanced)
        val saturationMatrix = ColorMatrix().apply {
            setSaturation(if (isNight) 1.22f else 1.18f)
        }
        val toneMatrix = if (isNight) {
            ColorMatrix(
                floatArrayOf(
                    0.92f, 0f, 0f, 0f, 8f,
                    0f, 0.92f, 0f, 0f, 10f,
                    0f, 0f, 0.92f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        } else {
            ColorMatrix(
                floatArrayOf(
                    1.04f, 0f, 0f, 0f, 12f,
                    0f, 1.04f, 0f, 0f, 12f,
                    0f, 0f, 1.04f, 0f, 12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        saturationMatrix.postConcat(toneMatrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(saturationMatrix)
        }
        canvas.drawBitmap(blurred, 0f, 0f, paint)
        blurred.recycle()
        return enhanced
    }

    /**
     * 按图片 EXIF 方向信息旋转或翻转位图，确保竖拍照片在裁剪页中方向正确。
     */
    private fun applyExifOrientation(bitmap: Bitmap, filePath: String): Bitmap {
        val orientation = try {
            ExifInterface(filePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun invalidateCache() {
        synchronized(cacheLock) {
            cachedRawBitmap = null
            cachedRawVersion = Long.MIN_VALUE
            cachedSoftBitmap = null
            cachedSoftVersion = Long.MIN_VALUE
        }
    }

    /**
     * 主动广播全局外观配置变更（如暗黑模式、液态玻璃渲染档位、莫奈强调色更新），
     * 供 Compose `ClashLiquidTheme(uiStore)` 及旧版视图立即同步刷新。
     */
    fun notifyAppearanceChanged() {
        notifyBackgroundChanged()
    }

    private fun notifyBackgroundChanged() {
        val dispatch = Runnable {
            for (listener in listeners) {
                listener.invoke()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dispatch.run()
        } else {
            mainHandler.post(dispatch)
        }
    }

    /**
     * 自定义相册图片的全屏等比铺满（CenterCrop）+ 日夜柔光薄纱渲染 Drawable。
     */
    private class CustomPhotoBackdropDrawable(
        private val bitmap: Bitmap,
        private val veilColor: Int,
    ) : Drawable() {
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = veilColor
        }
        private val drawMatrix = Matrix()

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            updateMatrix(bounds)
        }

        private fun updateMatrix(bounds: Rect) {
            val viewWidth = bounds.width().toFloat()
            val viewHeight = bounds.height().toFloat()
            val bmpWidth = bitmap.width.toFloat()
            val bmpHeight = bitmap.height.toFloat()
            if (viewWidth <= 0f || viewHeight <= 0f || bmpWidth <= 0f || bmpHeight <= 0f) {
                return
            }

            val scale = max(viewWidth / bmpWidth, viewHeight / bmpHeight)
            val dx = bounds.left + (viewWidth - bmpWidth * scale) * 0.5f
            val dy = bounds.top + (viewHeight - bmpHeight * scale) * 0.5f

            drawMatrix.reset()
            drawMatrix.setScale(scale, scale)
            drawMatrix.postTranslate(dx, dy)
        }

        override fun draw(canvas: Canvas) {
            if (bitmap.isRecycled) return
            if (drawMatrix.isIdentity) {
                updateMatrix(bounds)
            }
            canvas.save()
            canvas.clipRect(bounds)
            canvas.drawBitmap(bitmap, drawMatrix, bitmapPaint)
            canvas.drawRect(bounds, veilPaint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            bitmapPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bitmapPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    /**
     * 内置预设的全屏背景渲染：在柔和多段对角渐变基础上，叠加两团微弱光晕提升澎湃OS 质感。
     */
    private class PresetBackdropDrawable(
        colors: IntArray,
        private val background: AppBackground,
        private val isNight: Boolean,
        private val frostedForTextPage: Boolean,
    ) : Drawable() {
        private val baseGradient = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            colors
        )
        private val bloomPaintTop = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bloomPaintBottom = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textVeilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isNight) {
                Color.argb(46, 10, 14, 14)
            } else {
                Color.argb(56, 255, 255, 255)
            }
        }
        private val needsAmbientBloom = background != AppBackground.PureMinimal &&
            background != AppBackground.SoftPaper

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            baseGradient.bounds = bounds
            if (!needsAmbientBloom || bounds.width() <= 0 || bounds.height() <= 0) {
                return
            }

            val width = bounds.width().toFloat()
            val height = bounds.height().toFloat()
            val radius = max(width, height) * 0.62f

            val topGlowColor = when (background) {
                AppBackground.MintMist -> if (isNight) Color.argb(52, 20, 184, 166) else Color.argb(120, 255, 255, 255)
                AppBackground.OceanBreeze -> if (isNight) Color.argb(56, 56, 189, 248) else Color.argb(120, 255, 255, 255)
                AppBackground.TwilightLavender -> if (isNight) Color.argb(60, 167, 139, 250) else Color.argb(115, 255, 255, 255)
                AppBackground.WarmPeach -> if (isNight) Color.argb(54, 251, 146, 60) else Color.argb(120, 255, 255, 255)
                else -> Color.TRANSPARENT
            }
            val bottomGlowColor = when (background) {
                AppBackground.MintMist -> if (isNight) Color.argb(44, 16, 185, 129) else Color.argb(72, 110, 231, 183)
                AppBackground.OceanBreeze -> if (isNight) Color.argb(48, 99, 102, 241) else Color.argb(68, 125, 211, 252)
                AppBackground.TwilightLavender -> if (isNight) Color.argb(46, 232, 121, 249) else Color.argb(68, 196, 181, 253)
                AppBackground.WarmPeach -> if (isNight) Color.argb(46, 244, 114, 182) else Color.argb(70, 253, 186, 116)
                else -> Color.TRANSPARENT
            }

            bloomPaintTop.shader = RadialGradient(
                bounds.left + width * 0.18f,
                bounds.top + height * 0.14f,
                radius,
                topGlowColor,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            bloomPaintBottom.shader = RadialGradient(
                bounds.left + width * 0.85f,
                bounds.top + height * 0.82f,
                radius,
                bottomGlowColor,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            baseGradient.draw(canvas)
            if (needsAmbientBloom) {
                canvas.drawRect(bounds, bloomPaintTop)
                canvas.drawRect(bounds, bloomPaintBottom)
            }
            if (frostedForTextPage && background != AppBackground.PureMinimal) {
                canvas.drawRect(bounds, textVeilPaint)
            }
        }

        override fun setAlpha(alpha: Int) {
            baseGradient.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            baseGradient.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }
}
