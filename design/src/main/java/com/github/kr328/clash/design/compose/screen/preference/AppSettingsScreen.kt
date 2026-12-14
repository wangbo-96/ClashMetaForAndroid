package com.github.kr328.clash.design.compose.screen.preference

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.model.Behavior
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.preference.ClickablePreference
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.SwitchPreference
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import com.github.kr328.clash.design.preference.switch
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.service.store.ServiceStore
import kotlinx.coroutines.CoroutineScope

/**
 * “应用设置” 响应式偏好状态控制器（支持实时刷新背景副标题与 Clash 运行态启用状态，无需重建 Activity）。
 */
class AppSettingsPreferenceController(
    private val context: Context,
    private val uiStore: UiStore,
    val state: ComposePreferenceScreenState,
    private val backgroundPreference: ClickablePreference,
    private val dynamicNotificationPreference: SwitchPreference,
) {
    fun refreshBackgroundSummary() {
        val current = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        backgroundPreference.summary = context.getString(current.titleRes)
    }

    fun updateClashRunning(running: Boolean) {
        dynamicNotificationPreference.enabled = !running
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
        )

        switch(
            value = uiStore::autoCheckUpdate,
            icon = R.drawable.ic_baseline_update,
            title = R.string.auto_check_update,
            summary = R.string.auto_check_update_summary,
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
        ) {
            listener = OnChangedListener {
                AppBackgroundManager.notifyAppearanceChanged()
            }
        }

        backgroundPreference = clickable(
            title = R.string.background_settings,
            icon = R.drawable.ic_baseline_wallpaper,
        ) {
            clicked {
                onStartBackgroundSettings()
            }
        }

        switch(
            value = uiStore::hideAppIcon,
            icon = R.drawable.ic_baseline_hide,
            title = R.string.hide_app_icon_title,
            summary = R.string.hide_app_icon_desc,
        ) {
            listener = OnChangedListener {
                onHideIconChange(uiStore.hideAppIcon)
            }
        }

        switch(
            value = uiStore::hideFromRecents,
            icon = R.drawable.ic_baseline_stack,
            title = R.string.hide_from_recents_title,
            summary = R.string.hide_from_recents_desc,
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
        useLightweightCards = true,
        modifier = modifier,
    )
}
