package com.github.kr328.clash.design

import android.content.Context
import android.graphics.Color
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.github.kr328.clash.design.databinding.DesignAboutBinding
import com.github.kr328.clash.design.databinding.DesignSettingsBinding
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.applyEmbedded
import com.github.kr328.clash.design.util.applyFrom
import com.github.kr328.clash.design.util.bindAppBarElevation
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.root
import com.github.kr328.clash.design.view.IosIconBadgeDrawable
import com.github.kr328.clash.design.view.SoftGlassDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设置入口界面设计，支持独立 SettingsActivity 与主壳内嵌两种模式。
 * 采用轻盈双分组柔光玻璃卡片与主题色圆角图标徽章，与首页视觉语言保持一致。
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

    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)
    private val colorCardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    private val cardStrokeWidthPx = context.getPixels(R.dimen.card_stroke_width)
    private val cardRadiusPx = context.getPixels(R.dimen.main_section_card_radius).toFloat()

    private val groupCards = listOf(
        binding.settingsCoreCard,
        binding.settingsInfoCard,
    )
    private val dividers = listOf(
        binding.divider1,
        binding.divider2,
        binding.divider3,
        binding.divider4,
        binding.divider5,
    )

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
            if (summary.isNullOrBlank()) {
                binding.checkUpdateSubtext.visibility = View.GONE
            } else {
                binding.checkUpdateSubtext.visibility = View.VISIBLE
                binding.checkUpdateSubtext.text = summary
            }
        }
    }

    /**
     * 设置“关于”行的应用版本号副标题（例如 v2.11.38）。
     */
    suspend fun setAppVersion(versionName: String?) {
        withContext(Dispatchers.Main) {
            val trimmed = versionName?.trim().orEmpty()
            val formatted = when {
                trimmed.isEmpty() -> null
                trimmed.startsWith("v", ignoreCase = true) -> trimmed
                else -> "v$trimmed"
            }
            if (formatted == null) {
                binding.aboutSubtext.visibility = View.GONE
            } else {
                binding.aboutSubtext.visibility = View.VISIBLE
                binding.aboutSubtext.text = formatted
            }
        }
    }

    /**
     * 弹出应用与内核版本关于对话框。
     */
    suspend fun showAbout(versionName: String) {
        // 弹出关于弹窗时，同时给品牌 Logo 套上清透水晶玻璃圆环，与首页品牌徽章保持一致
        val isNight = AppBackgroundManager.isNightTheme(context)
        withContext(Dispatchers.Main) {
            val aboutBinding = DesignAboutBinding.inflate(context.layoutInflater).apply {
                this.versionName = versionName
            }
            IosIconBadgeDrawable.applyToBadge(
                badgeContainer = aboutBinding.aboutLogoBadge,
                iconView = null,
                tone = IosIconBadgeDrawable.Tone.BrandCrystal,
                isNight = isNight,
                shape = IosIconBadgeDrawable.Shape.Circle,
            )

            AlertDialog.Builder(context)
                .setView(aboutBinding.root)
                .show()
        }
    }

    /**
     * 刷新设置页两组卡片、柔光分割线与顶部栏的澎湃OS 柔光玻璃样式。
     */
    fun refreshBackgroundStyle(uiStore: UiStore) {
        binding.activityBarLayout.refreshBackgroundStyle()
        val background = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)
        val version = uiStore.appBackgroundVersion

        for (card in groupCards) {
            SoftGlassDrawable.applyToMaterialCard(
                card = card,
                cornerRadiusPx = cardRadiusPx,
                background = background,
                isNight = isNight,
                version = version,
                defaultSurfaceColor = colorSurface,
                defaultBorderColor = colorCardBorder,
                defaultStrokeWidthPx = cardStrokeWidthPx,
            )
        }

        // 玻璃卡片内部分割线用极柔和的半透明细线，避免深灰硬线破坏通透感
        val dividerColor = if (!background.isCustomVisual) {
            colorCardBorder
        } else if (isNight) {
            Color.argb(28, 255, 255, 255)
        } else {
            Color.argb(24, 0, 0, 0)
        }
        for (divider in dividers) {
            divider.setBackgroundColor(dividerColor)
        }

        // 为设置页 7 个入口统一套用当前主题色 iOS 26 液态玻璃圆角徽章
        IosIconBadgeDrawable.applyToBadge(
            binding.settingsAppBadge,
            binding.settingsAppIcon,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            binding.settingsNetworkBadge,
            binding.settingsNetworkIcon,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            binding.settingsOverrideBadge,
            binding.settingsOverrideIcon,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            binding.settingsMetaBadge,
            binding.settingsMetaIcon,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            binding.settingsHelpBadge,
            binding.settingsHelpIcon,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            binding.settingsUpdateBadge,
            binding.settingsUpdateIcon,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            binding.settingsAboutBadge,
            binding.settingsAboutIcon,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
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
        binding.scrollRoot.addOnScrollChangedListener { _, _, _, _, _ ->
            if (AppBackgroundManager.getEffectiveBackground(context) == AppBackground.CustomImage) {
                for (card in groupCards) {
                    card.getChildAt(0)?.invalidate()
                }
            }
        }
        refreshBackgroundStyle(UiStore(context))
    }

    fun request(request: Request) {
        requests.trySend(request)
    }
}
