package com.github.kr328.clash.design.compose.screen.preference

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.Preference
import com.github.kr328.clash.design.preference.SwitchPreference
import com.github.kr328.clash.design.preference.TipsPreference
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import com.github.kr328.clash.design.preference.switch
import com.github.kr328.clash.design.preference.tips
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.getHtml
import com.github.kr328.clash.service.model.AccessControlMode
import com.github.kr328.clash.service.store.ServiceStore
import kotlinx.coroutines.CoroutineScope

/**
 * “网络设置” 响应式偏好状态控制器（实时响应 Clash 启停切换 VPN 依赖项可用态，无需重建 Activity）。
 */
class NetworkSettingsPreferenceController(
    private val uiStore: UiStore,
    val state: ComposePreferenceScreenState,
    private val runningTipsPreference: TipsPreference,
    private val runningTipsText: CharSequence,
    private val vpnPreference: SwitchPreference,
    private val vpnDependencies: List<Preference>,
) {
    fun updateClashRunning(running: Boolean) {
        // 运行态在列表顶部展示页内横幅提示，既不会遮挡底部的“访问控制应用包列表”，也不会被其他 Toast 顶掉
        runningTipsPreference.text = if (running) runningTipsText else null
        if (running) {
            vpnPreference.enabled = false
            vpnDependencies.forEach { it.enabled = false }
        } else {
            vpnPreference.enabled = true
            val vpnEnabled = uiStore.enableVpn
            vpnDependencies.forEach { it.enabled = vpnEnabled }
        }
    }
}

fun buildNetworkSettingsPreferenceController(
    scope: CoroutineScope,
    context: Context,
    uiStore: UiStore,
    srvStore: ServiceStore,
    running: Boolean,
    onStartAccessControlList: () -> Unit,
    cachedSwitchStates: MutableMap<String, Boolean>? = null,
): NetworkSettingsPreferenceController {
    val vpnDependencies = mutableListOf<Preference>()
    val runningTipsText = context.getHtml(R.string.options_unavailable)
    lateinit var runningTipsPreference: TipsPreference
    lateinit var vpnPreference: SwitchPreference

    val screen = scope.preferenceScreen(context) {
        runningTipsPreference = tips(R.string.options_unavailable) {
            text = if (running) runningTipsText else null
        }

        vpnPreference = switch(
            value = uiStore::enableVpn,
            icon = R.drawable.ic_baseline_vpn_lock,
            title = R.string.route_system_traffic,
            summary = R.string.routing_via_vpn_service,
            initialValue = uiStore.enableVpn,
        ) {
            listener = OnChangedListener {
                vpnDependencies.forEach {
                    it.enabled = uiStore.enableVpn
                }
            }
        }

        category(R.string.vpn_service_options)

        switch(
            value = srvStore::bypassPrivateNetwork,
            title = R.string.bypass_private_network,
            summary = R.string.bypass_private_network_summary,
            initialValue = cachedSwitchStates?.get("bypass_private_network"),
            onValueResolved = { cachedSwitchStates?.put("bypass_private_network", it) },
            configure = vpnDependencies::add,
        )

        switch(
            value = srvStore::dnsHijacking,
            title = R.string.dns_hijacking,
            summary = R.string.dns_hijacking_summary,
            initialValue = cachedSwitchStates?.get("dns_hijacking"),
            onValueResolved = { cachedSwitchStates?.put("dns_hijacking", it) },
            configure = vpnDependencies::add,
        )

        switch(
            value = srvStore::allowBypass,
            title = R.string.allow_bypass,
            summary = R.string.allow_bypass_summary,
            initialValue = cachedSwitchStates?.get("allow_bypass"),
            onValueResolved = { cachedSwitchStates?.put("allow_bypass", it) },
            configure = vpnDependencies::add,
        )

        switch(
            value = srvStore::allowIpv6,
            title = R.string.allow_ipv6,
            summary = R.string.allow_ipv6_summary,
            initialValue = cachedSwitchStates?.get("allow_ipv6"),
            onValueResolved = { cachedSwitchStates?.put("allow_ipv6", it) },
            configure = vpnDependencies::add,
        )

        if (Build.VERSION.SDK_INT >= 29) {
            switch(
                value = srvStore::systemProxy,
                title = R.string.system_proxy,
                summary = R.string.system_proxy_summary,
                initialValue = cachedSwitchStates?.get("system_proxy"),
                onValueResolved = { cachedSwitchStates?.put("system_proxy", it) },
                configure = vpnDependencies::add,
            )
        }

        selectableList(
            value = srvStore::tunStackMode,
            values = arrayOf(
                "system",
                "gvisor",
                "mixed",
                "mips",
            ),
            valuesText = arrayOf(
                R.string.tun_stack_system,
                R.string.tun_stack_gvisor,
                R.string.tun_stack_mixed,
                R.string.tun_stack_mips,
            ),
            title = R.string.tun_stack_mode,
            configure = vpnDependencies::add,
        )

        selectableList(
            value = srvStore::accessControlMode,
            values = AccessControlMode.entries.toTypedArray(),
            valuesText = arrayOf(
                R.string.allow_all_apps,
                R.string.allow_selected_apps,
                R.string.deny_selected_apps,
            ),
            title = R.string.access_control_mode,
            configure = vpnDependencies::add,
        )

        // 访问控制应用包列表始终可用，不加入 vpnDependencies
        clickable(
            title = R.string.access_control_packages,
            summary = R.string.access_control_packages_summary,
        ) {
            clicked {
                onStartAccessControlList()
            }
        }
    }

    return NetworkSettingsPreferenceController(
        uiStore = uiStore,
        state = screen.state,
        runningTipsPreference = runningTipsPreference,
        runningTipsText = runningTipsText,
        vpnPreference = vpnPreference,
        vpnDependencies = vpnDependencies,
    ).apply {
        updateClashRunning(running)
    }
}

/**
 * 可复用的 Compose “网络设置” 页面入口。
 */
@Composable
fun NetworkSettingsScreen(
    screenState: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidPreferenceScreen(
        title = stringResource(R.string.network),
        state = screenState,
        onBackClick = onBackClick,
        useLightweightCards = false,
        modifier = modifier,
    )
}
