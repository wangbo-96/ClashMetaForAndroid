package com.github.kr328.clash

import android.content.Intent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.design.BackgroundSettingsDesign
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.AppBackgroundManager
import kotlinx.coroutines.isActive
import kotlinx.coroutines.selects.select

/**
 * 背景设置页：提供默认底色、6 套日夜预设与手机相册自定义图片入口，所有修改即时生效。
 */
class BackgroundSettingsActivity : BaseActivity<BackgroundSettingsDesign>() {
    override val usesFrostedTextBackdrop: Boolean = false

    override fun onGlobalBackgroundUpdated() {
        design?.refreshState()
    }

    override suspend fun main() {
        val design = BackgroundSettingsDesign(this, uiStore)
        setContentDesign(design)

        while (isActive) {
            select<Unit> {
                events.onReceive { event ->
                    if (event == Event.ActivityStart) {
                        design.refreshState()
                    }
                }
                design.requests.onReceive { request ->
                    when (request) {
                        is BackgroundSettingsDesign.Request.SelectPreset -> {
                            AppBackgroundManager.selectBackground(this@BackgroundSettingsActivity, request.background)
                            design.refreshState()
                        }
                        BackgroundSettingsDesign.Request.PickCustomImage -> {
                            pickAndCropCustomImage(design)
                        }
                    }
                }
            }
        }
    }

    /**
     * 调用系统照片选择器挑选图片（无需申请额外存储权限），选中后进入拖动缩放裁剪页。
     */
    private suspend fun pickAndCropCustomImage(design: BackgroundSettingsDesign) {
        val uri = startActivityForResult(
            ActivityResultContracts.PickVisualMedia(),
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        ) ?: return

        val cropIntent = BackgroundCropActivity::class.intent.apply {
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val result = startActivityForResult(
            ActivityResultContracts.StartActivityForResult(),
            cropIntent
        )
        if (result.resultCode == RESULT_OK) {
            design.refreshState()
            design.showToast(DesignR.string.background_applied, ToastDuration.Short)
        }
    }
}
