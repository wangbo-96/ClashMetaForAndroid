package com.github.kr328.clash.design

import android.content.Context
import android.os.Build
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.Preference
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import com.github.kr328.clash.design.preference.switch
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.service.model.AccessControlMode
import com.github.kr328.clash.service.store.ServiceStore
import kotlinx.coroutines.launch

/**
 * 可复用的 Compose “网络设置” 页面入口（供 [NetworkSettingsDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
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
        useLightweightCards = true,
        modifier = modifier,
    )
}

class NetworkSettingsDesign(
    context: Context,
    uiStore: UiStore,
    srvStore: ServiceStore,
    running: Boolean,
) : Design<NetworkSettingsDesign.Request>(context) {
    enum class Request {
        StartAccessControlList
    }

    private val screen = preferenceScreen(context) {
        val vpnDependencies: MutableList<Preference> = mutableListOf()

        val vpn = switch(
            value = uiStore::enableVpn,
            icon = R.drawable.ic_baseline_vpn_lock,
            title = R.string.route_system_traffic,
            summary = R.string.routing_via_vpn_service,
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
            configure = vpnDependencies::add,
        )

        switch(
            value = srvStore::dnsHijacking,
            title = R.string.dns_hijacking,
            summary = R.string.dns_hijacking_summary,
            configure = vpnDependencies::add,
        )

        switch(
            value = srvStore::allowBypass,
            title = R.string.allow_bypass,
            summary = R.string.allow_bypass_summary,
            configure = vpnDependencies::add,
        )

        switch(
            value = srvStore::allowIpv6,
            title = R.string.allow_ipv6,
            summary = R.string.allow_ipv6_summary,
            configure = vpnDependencies::add,
        )

        if (Build.VERSION.SDK_INT >= 29) {
            switch(
                value = srvStore::systemProxy,
                title = R.string.system_proxy,
                summary = R.string.system_proxy_summary,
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
            values = AccessControlMode.values(),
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
                requests.trySend(Request.StartAccessControlList)
            }
        }

        if (running) {
            vpn.enabled = false
            vpnDependencies.forEach {
                it.enabled = false
            }
        } else {
            vpn.listener?.onChanged()
        }
    }

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        NetworkSettingsScreen(
            screenState = screen.state,
            onBackClick = { context.navigateBack() },
        )
    }

    init {
        if (running) {
            launch {
                showToast(R.string.options_unavailable, ToastDuration.Indefinite)
            }
        }
    }
}
