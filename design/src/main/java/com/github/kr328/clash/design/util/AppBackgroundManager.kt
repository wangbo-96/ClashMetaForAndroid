package com.github.kr328.clash.design.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 全局背景管理器：负责相册自定义图片的私有目录存储、裁剪保存、原图内存缓存以及跨页面即时通知。
 * 全应用已移除所有预模糊位图与莫奈取色逻辑，统一以清晰原图/默认液态背景配合高通透玻璃展示。
 */
object AppBackgroundManager {
    private const val BACKGROUND_DIR_NAME = "backgrounds"
    private const val CUSTOM_IMAGE_FILE_NAME = "custom_background.jpg"
    private const val MAX_SAVED_IMAGE_EDGE = 1440

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val cacheLock = Any()

    // 内存缓存：按自定义图片版本号复用清晰原图，避免页面切换重复解码或闪烁
    private var cachedRawVersion: Long = Long.MIN_VALUE
    private var cachedRawBitmap: Bitmap? = null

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
     * 注册全局外观与背景变化监听，用于所有已打开页面即时刷新。
     */
    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    /**
     * 注销全局外观与背景变化监听，避免 Activity 销毁后发生内存泄漏。
     */
    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /**
     * 切换背景（默认或已保存的相册图片）并立即广播给全部已创建页面。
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
            val uiStore = UiStore(context)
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
        }
    }

    /**
     * 主动广播全局外观配置变更（如暗黑模式、相册图片或液态玻璃渲染档位更新），
     * 供 Compose `ClashLiquidTheme(uiStore)` 立即同步刷新。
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
}
