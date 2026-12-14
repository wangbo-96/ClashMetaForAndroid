package com.github.kr328.clash.design

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.screen.background.BackgroundCropScreen
import com.github.kr328.clash.design.compose.screen.background.ImageCropState

/**
 * 相册图片裁剪页设计，承载全屏纯 Compose 拖动缩放裁剪画布与底部操作栏。
 */
class BackgroundCropDesign(
    context: Context,
) : Design<BackgroundCropDesign.Request>(context) {
    enum class Request {
        Cancel,
        Confirm,
    }

    private val cropState = ImageCropState()
    private var savingState: Boolean by mutableStateOf(false)

    override val root: View = createComposeRoot(showGlobalWallpaper = false) { _, _ ->
        BackgroundCropScreen(
            cropState = cropState,
            saving = savingState,
            onCancel = { requestCancel() },
            onConfirm = { requestConfirm() },
        )
    }

    /**
     * 设置待裁剪的原图，并以当前屏幕宽高比对齐裁剪框。
     */
    fun setSourceBitmap(bitmap: Bitmap) {
        val dm = context.resources.displayMetrics
        val screenRatio = if (dm.heightPixels > 0) {
            dm.widthPixels.toFloat() / dm.heightPixels.toFloat()
        } else {
            9f / 19.5f
        }
        cropState.setSourceBitmap(bitmap, screenRatio)
    }

    /**
     * 按当前画面裁剪导出高清背景图。
     */
    fun renderCroppedBitmap(): Bitmap? {
        return cropState.renderCroppedBitmap()
    }

    /**
     * 切换保存中状态，防止重复点击确认或取消按钮。
     */
    fun setSaving(isSaving: Boolean) {
        savingState = isSaving
    }

    fun requestCancel() {
        if (savingState) return
        requests.trySend(Request.Cancel)
    }

    fun requestConfirm() {
        if (savingState) return
        requests.trySend(Request.Confirm)
    }
}
