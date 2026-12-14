package com.github.kr328.clash.design.store

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.github.kr328.clash.common.store.Store
import com.github.kr328.clash.common.store.asStoreProvider
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.model.AppAccent
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.AppInfoSort
import com.github.kr328.clash.design.model.DarkMode

class UiStore(context: Context) {
    private val store = Store(
        context
            .getSharedPreferences(PREFERENCE_NAME, Context.MODE_PRIVATE)
            .asStoreProvider()
    )

    var enableVpn: Boolean by store.boolean(
        key = "enable_vpn",
        defaultValue = true
    )

    var darkMode: DarkMode by store.enum(
        key = "dark_mode",
        defaultValue = DarkMode.Auto,
        values = DarkMode.values()
    )

    var hideAppIcon: Boolean by store.boolean(
        key = "hide_app_icon",
        defaultValue = context.packageManager.getComponentEnabledSetting(context.mainActivityAlias)
            .let { state ->
                state != PackageManager.COMPONENT_ENABLED_STATE_ENABLED &&
                        state != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            },
    )

    var hideFromRecents: Boolean by store.boolean(
        key = "hide_from_recents",
        defaultValue = false,
    )

    var proxyExcludeNotSelectable by store.boolean(
        key = "proxy_exclude_not_selectable",
        defaultValue = false,
    )

    var proxyLine: Int by store.int(
        key = "proxy_line",
        defaultValue = 2
    )

    var proxySort: ProxySort by store.enum(
        key = "proxy_sort",
        defaultValue = ProxySort.Default,
        values = ProxySort.values()
    )

    var proxyLastGroup: String by store.string(
        key = "proxy_last_group",
        defaultValue = ""
    )

    var accessControlSort: AppInfoSort by store.enum(
        key = "access_control_sort",
        defaultValue = AppInfoSort.Label,
        values = AppInfoSort.values(),
    )

    var accessControlReverse: Boolean by store.boolean(
        key = "access_control_reverse",
        defaultValue = false
    )

    var accessControlSystemApp: Boolean by store.boolean(
        key = "access_control_system_app",
        defaultValue = false,
    )

    // 是否启用每天一次的自动静默检查更新
    var autoCheckUpdate: Boolean by store.boolean(
        key = "auto_check_update",
        defaultValue = true,
    )

    // 上次成功完成更新检查的时间戳（毫秒），用于控制自动检查冷却间隔
    var lastUpdateCheckTime: Long by store.long(
        key = "last_update_check_time",
        defaultValue = 0L,
    )

    // 用户点击“忽略此版本”后记录的版本号，自动检查时跳过弹窗提醒
    var ignoredUpdateVersionCode: Int by store.int(
        key = "ignored_update_version_code",
        defaultValue = 0,
    )

    // 全局背景预设类型（默认 / 内置预设 / 相册图片）
    var appBackground: AppBackground by store.enum(
        key = "app_background",
        defaultValue = AppBackground.Default,
        values = AppBackground.values(),
    )

    // 自定义相册背景图版本号，每次重新选图或裁剪后递增，用于驱动全局缓存刷新
    var appBackgroundVersion: Long by store.long(
        key = "app_background_version",
        defaultValue = 0L,
    )

    // 从自定义相册照片自动提取的莫奈联动主题强调色
    var customImageAccent: AppAccent by store.enum(
        key = "custom_image_accent",
        defaultValue = AppAccent.Mint,
        values = AppAccent.values(),
    )

    // 液态玻璃渲染档位（自动 / 完整折射 / 轻量模糊 / 柔光磨砂 / 关闭）
    var liquidGlassTier: GlassRenderTier by store.enum(
        key = "liquid_glass_tier",
        defaultValue = GlassRenderTier.Auto,
        values = GlassRenderTier.entries.toTypedArray(),
    )

    companion object {
        private const val PREFERENCE_NAME = "ui"

        val Context.mainActivityAlias: ComponentName
            get() = ComponentName(this, "com.github.kr328.clash.MainActivityAlias")
    }
}