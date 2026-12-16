package com.github.kr328.clash.design.compose.screen.preference

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.compose.preference.SwitchNode
import com.github.kr328.clash.design.model.Behavior
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.preference.ClickablePreference
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.SwitchPreference
import com.github.kr328.clash.design.preference.addNode
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import com.github.kr328.clash.design.preference.switch
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.service.store.ServiceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * “应用设置” 响应式偏好状态控制器（支持实时刷新外观档位副标题与 Clash 运行态启用状态，无需重建 Activity）。
 */
class AppSettingsPreferenceController(
    private val context: Context,
    private val uiStore: UiStore,
    val state: ComposePreferenceScreenState,
    private val backgroundPreference: ClickablePreference,
    private val dynamicNotificationPreference: SwitchPreference,
) {
    fun refreshBackgroundSummary() {
        val selectedTier = uiStore.liquidGlassTier
        if (selectedTier == GlassRenderTier.Auto) {
            val effectiveTier = GlassRenderTier.resolveAutoEffectiveTier(context)
            backgroundPreference.summary = context.getString(
                R.string.settings_liquid_appearance_subtitle_format,
                context.getString(tierLabelRes(GlassRenderTier.Auto)),
                context.getString(tierLabelRes(effectiveTier)),
            )
            return
        }
        backgroundPreference.summary = context.getString(tierLabelRes(selectedTier))
    }

    fun updateClashRunning(running: Boolean) {
        dynamicNotificationPreference.enabled = !running
    }

    private fun tierLabelRes(tier: GlassRenderTier): Int = when (tier) {
        GlassRenderTier.Auto -> R.string.liquid_glass_tier_auto
        GlassRenderTier.FullRefraction -> R.string.liquid_glass_tier_full
        GlassRenderTier.Lightweight -> R.string.liquid_glass_tier_lightweight
        GlassRenderTier.Off -> R.string.liquid_glass_tier_off
    }
}

fun buildAppSettingsPreferenceController(
    scope: CoroutineScope,
    context: Context,
    uiStore: UiStore,
    srvStore: ServiceStore,
    behavior: Behavior,
    running: Boolean,
    onHideIconChange: (hide: Boolean) -> Unit,
    onHideFromRecentsChange: (hide: Boolean) -> Unit,
    onStartBackgroundSettings: () -> Unit,
    cachedSwitchStates: MutableMap<String, Boolean>? = null,
): AppSettingsPreferenceController {
    lateinit var backgroundPreference: ClickablePreference
    lateinit var dynamicNotificationPreference: SwitchPreference

    val screen = scope.preferenceScreen(context) {
        category(R.string.behavior)

        switch(
            value = behavior::autoRestart,
            icon = R.drawable.ic_baseline_restore,
            title = R.string.auto_restart,
            summary = R.string.allow_clash_auto_restart,
            initialValue = cachedSwitchStates?.get("auto_restart"),
            onValueResolved = { cachedSwitchStates?.put("auto_restart", it) },
        )

        switch(
            value = uiStore::autoCheckUpdate,
            icon = R.drawable.ic_baseline_update,
            title = R.string.auto_check_update,
            summary = R.string.auto_check_update_summary,
            initialValue = uiStore.autoCheckUpdate,
        )

        category(R.string.interface_)

        selectableList(
            value = uiStore::darkMode,
            values = DarkMode.entries.toTypedArray(),
            valuesText = arrayOf(
                R.string.follow_system_android_10,
                R.string.always_light,
                R.string.always_dark,
            ),
            icon = R.drawable.ic_baseline_brightness_4,
            title = R.string.dark_mode,
            initialValue = uiStore.darkMode,
        ) {
            listener = OnChangedListener {
                AppBackgroundManager.notifyAppearanceChanged()
            }
        }

        backgroundPreference = clickable(
            title = R.string.settings_liquid_appearance_title,
            icon = R.drawable.ic_baseline_wallpaper,
        ) {
            clicked {
                onStartBackgroundSettings()
            }
        }

        // 开启“隐藏应用图标”前必须先弹窗明示拨号恢复代码（*#*#252746382#*#*），防止用户误操作后找不到应用入口
        val hideIconNode = SwitchNode(
            id = state.nextId(),
            initialTitle = context.getString(R.string.hide_app_icon_title),
            initialIconRes = R.drawable.ic_baseline_hide,
            initialSummary = context.getString(R.string.hide_app_icon_desc),
            initialChecked = uiStore.hideAppIcon,
            initialInitialized = true,
        )
        addNode(hideIconNode)
        var confirmingHideIcon = false
        hideIconNode.onToggle = {
            if (confirmingHideIcon) {
                // 弹窗确认过程中忽略重复点击，避免叠加多层对话框
            } else if (!hideIconNode.checked) {
                confirmingHideIcon = true
                launch(Dispatchers.Main) {
                    try {
                        val confirmed = context.showLiquidAlertDialog(
                            title = context.getString(R.string.hide_app_icon_confirm_title),
                            message = context.getString(R.string.hide_app_icon_confirm_message),
                            positiveText = context.getString(R.string.hide_app_icon_confirm_action),
                            negativeText = context.getString(R.string.cancel),
                            cancelable = true,
                        ) == AlertDialogAction.Positive
                        if (confirmed) {
                            hideIconNode.checked = true
                            withContext(Dispatchers.IO) {
                                uiStore.hideAppIcon = true
                            }
                            onHideIconChange(true)
                        }
                    } finally {
                        confirmingHideIcon = false
                    }
                }
            } else {
                hideIconNode.checked = false
                launch(Dispatchers.Main) {
                    withContext(Dispatchers.IO) {
                        uiStore.hideAppIcon = false
                    }
                    onHideIconChange(false)
                }
            }
        }

        switch(
            value = uiStore::hideFromRecents,
            icon = R.drawable.ic_baseline_stack,
            title = R.string.hide_from_recents_title,
            summary = R.string.hide_from_recents_desc,
            initialValue = uiStore.hideFromRecents,
        ) {
            listener = OnChangedListener {
                onHideFromRecentsChange(uiStore.hideFromRecents)
            }
        }

        category(R.string.service)

        dynamicNotificationPreference = switch(
            value = srvStore::dynamicNotification,
            icon = R.drawable.ic_baseline_domain,
            title = R.string.show_traffic,
            summary = R.string.show_traffic_summary,
            initialValue = cachedSwitchStates?.get("dynamic_notification"),
            onValueResolved = { cachedSwitchStates?.put("dynamic_notification", it) },
        ) {
            enabled = !running
        }
    }

    return AppSettingsPreferenceController(
        context = context,
        uiStore = uiStore,
        state = screen.state,
        backgroundPreference = backgroundPreference,
        dynamicNotificationPreference = dynamicNotificationPreference,
    ).apply {
        refreshBackgroundSummary()
    }
}

/**
 * 可复用的 Compose “应用设置” 页面入口。
 */
@Composable
fun AppSettingsScreen(
    screenState: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidPreferenceScreen(
        title = stringResource(R.string.app),
        state = screenState,
        onBackClick = onBackClick,
        useLightweightCards = false,
        modifier = modifier,
    )
}
