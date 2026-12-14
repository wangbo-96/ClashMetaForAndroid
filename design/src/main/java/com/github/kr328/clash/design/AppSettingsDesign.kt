package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.model.Behavior
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.preference.ClickablePreference
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import com.github.kr328.clash.design.preference.switch
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.service.store.ServiceStore

/**
 * 可复用的 Compose “应用设置” 页面入口（供 [AppSettingsDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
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

class AppSettingsDesign(
    context: Context,
    private val uiStore: UiStore,
    srvStore: ServiceStore,
    behavior: Behavior,
    running: Boolean,
    onHideIconChange: (hide: Boolean) -> Unit,
) : Design<AppSettingsDesign.Request>(context) {
    enum class Request {
        ReCreateAllActivities,
        StartBackgroundSettings,
    }

    private var backgroundPreference: ClickablePreference? = null

    private val screen = preferenceScreen(context) {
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
            values = DarkMode.values(),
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
                requests.trySend(Request.ReCreateAllActivities)
            }
        }

        backgroundPreference = clickable(
            title = R.string.background_settings,
            icon = R.drawable.ic_baseline_wallpaper,
        ) {
            clicked {
                requests.trySend(Request.StartBackgroundSettings)
            }
        }

        switch(
            value = uiStore::hideAppIcon,
            icon = R.drawable.ic_baseline_hide,
            title = R.string.hide_app_icon_title,
            summary = R.string.hide_app_icon_desc,
        ) {
            listener = OnChangedListener {
                onHideIconChange(uiStore::hideAppIcon.get())
            }
        }

        switch(
            value = uiStore::hideFromRecents,
            icon = R.drawable.ic_baseline_stack,
            title = R.string.hide_from_recents_title,
            summary = R.string.hide_from_recents_desc,
        ) {
            listener = OnChangedListener {
                requests.trySend(Request.ReCreateAllActivities)
            }
        }

        category(R.string.service)

        switch(
            value = srvStore::dynamicNotification,
            icon = R.drawable.ic_baseline_domain,
            title = R.string.show_traffic,
            summary = R.string.show_traffic_summary,
        ) {
            enabled = !running
        }
    }

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        AppSettingsScreen(
            screenState = screen.state,
            onBackClick = { context.navigateBack() },
        )
    }

    /**
     * 刷新“背景设置”条目副标题，实时反映最新选中的背景预设或相册图片。
     */
    fun refreshBackgroundSummary() {
        val current = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        backgroundPreference?.summary = context.getString(current.titleRes)
    }

    init {
        refreshBackgroundSummary()
    }
}
