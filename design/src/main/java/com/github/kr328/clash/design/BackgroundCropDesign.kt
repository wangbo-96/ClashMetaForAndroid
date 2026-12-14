package com.github.kr328.clash.design

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import com.github.kr328.clash.design.databinding.DesignBackgroundCropBinding
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.root

/**
 * 相册图片裁剪页设计，承载全屏拖动缩放裁剪视图与底部操作栏。
 */
class BackgroundCropDesign(
    context: Context,
) : Design<BackgroundCropDesign.Request>(context) {
    enum class Request {
        Cancel,
        Confirm,
    }

    private val binding = DesignBackgroundCropBinding
        .inflate(context.layoutInflater, context.root, false)

    private var saving: Boolean = false

    override val root: View
        get() = binding.root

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
        binding.cropView.setSourceBitmap(bitmap, screenRatio)
        syncCropInsets()
    }

    /**
     * 按当前画面裁剪导出高清背景图。
     */
    fun renderCroppedBitmap(): Bitmap? {
        return binding.cropView.renderCroppedBitmap()
    }

    /**
     * 切换保存中状态，防止重复点击确认按钮。
     */
    fun setSaving(isSaving: Boolean) {
        saving = isSaving
        binding.confirmCard.isEnabled = !isSaving
        binding.cancelCard.isEnabled = !isSaving
        binding.savingProgress.visibility = if (isSaving) View.VISIBLE else View.GONE
        binding.confirmText.text = context.getString(
            if (isSaving) R.string.crop_background_saving else R.string.crop_background_confirm
        )
    }

    fun requestCancel() {
        if (saving) return
        requests.trySend(Request.Cancel)
    }

    fun requestConfirm() {
        if (saving) return
        requests.trySend(Request.Confirm)
    }

    private fun syncCropInsets() {
        binding.cropView.post {
            val topHeight = binding.cropTopBar.height.toFloat()
            val bottomHeight = binding.cropBottomBar.height.toFloat()
            if (topHeight > 0f || bottomHeight > 0f) {
                binding.cropView.setCropInsets(topHeight, bottomHeight)
            }
        }
    }

    init {
        binding.self = this

        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            syncCropInsets()
        }
        binding.cropTopBar.addOnLayoutChangeListener(layoutListener)
        binding.cropBottomBar.addOnLayoutChangeListener(layoutListener)
    }
}
