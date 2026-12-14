package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.screen.background.BackgroundSettingsScreen
import com.github.kr328.clash.design.compose.screen.background.BackgroundSettingsUiState
import com.github.kr328.clash.design.model.AppAccent
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager

/**
 * 背景设置页面设计：顶部实时预览主界面卡片与底栏的 iOS 26 液态玻璃效果，
 * 下方提供默认、6 套预设与相册图片双列选择网格、莫奈强调色板以及液态玻璃渲染档位切换。
 */
class BackgroundSettingsDesign(
    context: Context,
    private val uiStore: UiStore,
) : Design<BackgroundSettingsDesign.Request>(context) {
    sealed class Request {
        data class SelectPreset(val background: AppBackground) : Request()
        object PickCustomImage : Request()
    }

    private var uiState by mutableStateOf(captureState())

    override val root: View = createComposeRoot(frostedForTextPage = false) { _, _ ->
        BackgroundSettingsScreen(
            state = uiState,
            onBackClick = { context.navigateBack() },
            onSelectPreset = { background ->
                requests.trySend(Request.SelectPreset(background))
            },
            onPickCustomImage = { requestPickImage() },
            onSelectCustomAccent = { accent ->
                applyCustomImageAccent(accent)
            },
            onSelectGlassTier = { tier ->
                applyGlassRenderTier(tier)
            },
        )
    }

    fun requestPickImage() {
        requests.trySend(Request.PickCustomImage)
    }

    /**
     * 按当前已选背景、莫奈强调色与液态玻璃渲染档位刷新页面快照。
     */
    fun refreshState() {
        uiState = captureState()
    }

    private fun applyCustomImageAccent(accent: AppAccent) {
        if (AppBackgroundManager.getEffectiveBackground(context, uiStore) != AppBackground.CustomImage) {
            return
        }
        uiStore.customImageAccent = accent
        AppBackgroundManager.selectBackground(context, AppBackground.CustomImage)
        refreshState()
    }

    private fun applyGlassRenderTier(tier: GlassRenderTier) {
        uiStore.liquidGlassTier = tier
        AppBackgroundManager.notifyAppearanceChanged()
        refreshState()
    }

    private fun captureState(): BackgroundSettingsUiState {
        return BackgroundSettingsUiState(
            activeBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore),
            effectiveAccent = AppBackgroundManager.getEffectiveAccent(context, uiStore),
            hasCustomImage = AppBackgroundManager.hasCustomImage(context),
            backgroundVersion = uiStore.appBackgroundVersion,
            selectedGlassTier = uiStore.liquidGlassTier,
        )
    }
}
