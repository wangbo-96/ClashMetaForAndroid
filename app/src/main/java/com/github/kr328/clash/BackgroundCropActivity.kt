package com.github.kr328.clash

import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import com.github.kr328.clash.common.compat.isLightNavigationBarCompat
import com.github.kr328.clash.common.compat.isLightStatusBarsCompat
import com.github.kr328.clash.design.BackgroundCropDesign
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.AppBackgroundManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

/**
 * 相册自定义背景拖动缩放裁剪页：独立 Activity 承载，天然适配系统跨页预见式返回动画。
 */
class BackgroundCropActivity : BaseActivity<BackgroundCropDesign>() {
    override val supportsGlobalBackdrop: Boolean = false

    private var loadedSourceBitmap: Bitmap? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 裁剪页固定为深色全屏画布，无论浅色还是暗黑模式均保持白色状态栏与导航栏图标
        if (Build.VERSION.SDK_INT >= 23) {
            window.isLightStatusBarsCompat = false
        }
        if (Build.VERSION.SDK_INT >= 27) {
            window.isLightNavigationBarCompat = false
        }
    }

    override suspend fun main() {
        val imageUri = intent.data
        if (imageUri == null) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        val design = BackgroundCropDesign(this)
        setContentDesign(design)

        val decoded = withContext(Dispatchers.IO) {
            AppBackgroundManager.decodeSourceImageForCrop(this@BackgroundCropActivity, imageUri)
        }
        if (decoded == null) {
            design.showToast(DesignR.string.background_image_load_failed, ToastDuration.Long)
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        loadedSourceBitmap = decoded
        design.setSourceBitmap(decoded)

        while (isActive) {
            select<Unit> {
                events.onReceive { }
                design.requests.onReceive { request ->
                    when (request) {
                        BackgroundCropDesign.Request.Cancel -> {
                            onBackPressedDispatcher.onBackPressed()
                        }
                        BackgroundCropDesign.Request.Confirm -> {
                            saveCroppedResult(design)
                        }
                    }
                }
            }
        }
    }

    private suspend fun saveCroppedResult(design: BackgroundCropDesign) {
        design.setSaving(true)
        val cropped = design.renderCroppedBitmap()
        if (cropped == null) {
            design.setSaving(false)
            design.showToast(DesignR.string.background_image_save_failed, ToastDuration.Long)
            return
        }

        val saved = try {
            withContext(Dispatchers.IO) {
                AppBackgroundManager.saveCustomBackground(this@BackgroundCropActivity, cropped)
            }
        } finally {
            cropped.recycle()
        }

        if (saved) {
            setResult(RESULT_OK)
            finish()
        } else {
            design.setSaving(false)
            design.showToast(DesignR.string.background_image_save_failed, ToastDuration.Long)
        }
    }

    override fun onDestroy() {
        loadedSourceBitmap?.let { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
        loadedSourceBitmap = null
        super.onDestroy()
    }
}
