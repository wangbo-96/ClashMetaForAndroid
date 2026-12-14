package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.github.kr328.clash.design.databinding.DesignAboutBinding
import com.github.kr328.clash.design.databinding.DesignSettingsBinding
import com.github.kr328.clash.design.util.applyEmbedded
import com.github.kr328.clash.design.util.applyFrom
import com.github.kr328.clash.design.util.bindAppBarElevation
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.root
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设置入口界面设计，支持独立 SettingsActivity 与主壳内嵌两种模式。
 */
class SettingsDesign(
    context: Context,
    val embeddedInMain: Boolean = false,
) : Design<SettingsDesign.Request>(context) {
    enum class Request {
        StartApp, StartNetwork, StartOverride, StartMetaFeature, StartHelp, CheckUpdate, StartAbout,
    }

    private val binding = DesignSettingsBinding
        .inflate(context.layoutInflater, context.root, false)

    /**
     * 嵌入主壳时在滚动区域底部预留悬浮导航栏避让高度；独立页面模式为 0。
     */
    val bottomClearance: Float = if (embeddedInMain) {
        context.getPixels(R.dimen.main_bottom_nav_clearance).toFloat()
    } else {
        0f
    }

    override val root: View
        get() = binding.root

    /**
     * 更新“检查更新”行的副标题状态文案（例如正在检查 / 已是最新 / 发现新版本）。
     */
    suspend fun setUpdateSummary(summary: String?) {
        withContext(Dispatchers.Main) {
            binding.checkUpdateActionLabel.subtext = summary
        }
    }

    /**
     * 设置“关于”行的应用版本号副标题（例如 v2.11.38）。
     */
    suspend fun setAppVersion(versionName: String?) {
        withContext(Dispatchers.Main) {
            val trimmed = versionName?.trim().orEmpty()
            binding.aboutActionLabel.subtext = when {
                trimmed.isEmpty() -> null
                trimmed.startsWith("v", ignoreCase = true) -> trimmed
                else -> "v$trimmed"
            }
        }
    }

    /**
     * 弹出应用与内核版本关于对话框。
     */
    suspend fun showAbout(versionName: String) {
        withContext(Dispatchers.Main) {
            val aboutBinding = DesignAboutBinding.inflate(context.layoutInflater).apply {
                this.versionName = versionName
            }

            AlertDialog.Builder(context)
                .setView(aboutBinding.root)
                .show()
        }
    }

    /**
     * 将设置页滚动区域平滑滚动回顶部。
     */
    fun scrollToTop() {
        binding.scrollRoot.smoothScrollTo(0, 0)
    }

    init {
        binding.self = this

        if (embeddedInMain) {
            binding.activityBarLayout.applyEmbedded(context.getString(R.string.settings))
        } else {
            binding.activityBarLayout.applyFrom(context)
        }

        binding.scrollRoot.bindAppBarElevation(binding.activityBarLayout)
    }

    fun request(request: Request) {
        requests.trySend(request)
    }
}
