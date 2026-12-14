package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.preference.NullableTextAdapter
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.Preference
import com.github.kr328.clash.design.preference.TextAdapter
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.editableText
import com.github.kr328.clash.design.preference.editableTextList
import com.github.kr328.clash.design.preference.editableTextMap
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList

/**
 * 可复用的 Compose “覆写设置” 页面入口（供 [OverrideSettingsDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 */
@Composable
fun OverrideSettingsScreen(
    screenState: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidPreferenceScreen(
        title = stringResource(R.string.override),
        state = screenState,
        onBackClick = onBackClick,
        topBarActions = {
            LiquidIconButton(
                icon = Icons.Rounded.Replay,
                contentDescription = stringResource(R.string.reset),
                onClick = onResetClick,
                size = 40.dp,
                useGlassBackground = false,
            )
        },
        useLightweightCards = true,
        modifier = modifier,
    )
}

class OverrideSettingsDesign(
    context: Context,
    configuration: ConfigurationOverride,
) : Design<OverrideSettingsDesign.Request>(context) {
    enum class Request {
        ResetOverride
    }

    private val screen = preferenceScreen(context) {
        val booleanValues: Array<Boolean?> = arrayOf(
            null,
            true,
            false,
        )
        val booleanValuesText: Array<Int> = arrayOf(
            R.string.dont_modify,
            R.string.enabled,
            R.string.disabled,
        )

        category(R.string.general)

        editableText(
            value = configuration::httpPort,
            adapter = NullableTextAdapter.Port,
            title = R.string.http_port,
            placeholder = R.string.dont_modify,
            empty = R.string.disabled,
        )

        editableText(
            value = configuration::socksPort,
            adapter = NullableTextAdapter.Port,
            title = R.string.socks_port,
            placeholder = R.string.dont_modify,
            empty = R.string.disabled,
        )

        editableText(
            value = configuration::redirectPort,
            adapter = NullableTextAdapter.Port,
            title = R.string.redirect_port,
            placeholder = R.string.dont_modify,
            empty = R.string.disabled,
        )

        editableText(
            value = configuration::tproxyPort,
            adapter = NullableTextAdapter.Port,
            title = R.string.tproxy_port,
            placeholder = R.string.dont_modify,
            empty = R.string.disabled,
        )

        editableText(
            value = configuration::mixedPort,
            adapter = NullableTextAdapter.Port,
            title = R.string.mixed_port,
            placeholder = R.string.dont_modify,
            empty = R.string.disabled,
        )

        editableTextList(
            value = configuration::authentication,
            adapter = TextAdapter.String,
            title = R.string.authentication,
            placeholder = R.string.dont_modify,
        )

        selectableList(
            value = configuration::allowLan,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.allow_lan,
        )

        selectableList(
            value = configuration::ipv6,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.ipv6,
        )

        editableText(
            value = configuration::bindAddress,
            adapter = NullableTextAdapter.String,
            title = R.string.bind_address,
            placeholder = R.string.dont_modify,
            empty = R.string.default_,
        )

        editableText(
            value = configuration::externalController,
            adapter = NullableTextAdapter.String,
            title = R.string.external_controller,
            placeholder = R.string.dont_modify,
            empty = R.string.default_,
        )

        editableText(
            value = configuration::externalControllerTLS,
            adapter = NullableTextAdapter.String,
            title = R.string.external_controller_tls,
            placeholder = R.string.dont_modify,
            empty = R.string.default_,
        )

        editableTextList(
            value = configuration.externalControllerCors::allowOrigins,
            adapter = TextAdapter.String,
            title = R.string.allow_origins,
            placeholder = R.string.dont_modify,
        )

        selectableList(
            value = configuration.externalControllerCors::allowPrivateNetwork,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.allow_private_network,
        )

        editableText(
            value = configuration::secret,
            adapter = NullableTextAdapter.String,
            title = R.string.secret,
            placeholder = R.string.dont_modify,
            empty = R.string.default_,
        )

        selectableList(
            value = configuration::mode,
            values = arrayOf(
                null,
                TunnelState.Mode.Direct,
                TunnelState.Mode.Global,
                TunnelState.Mode.Rule,
            ),
            valuesText = arrayOf(
                R.string.dont_modify,
                R.string.direct_mode,
                R.string.global_mode,
                R.string.rule_mode,
            ),
            title = R.string.mode,
        )

        selectableList(
            value = configuration::logLevel,
            values = arrayOf(
                null,
                LogMessage.Level.Info,
                LogMessage.Level.Warning,
                LogMessage.Level.Error,
                LogMessage.Level.Debug,
                LogMessage.Level.Silent,
            ),
            valuesText = arrayOf(
                R.string.dont_modify,
                R.string.info,
                R.string.warning,
                R.string.error,
                R.string.debug,
                R.string.silent,
            ),
            title = R.string.log_level,
        )

        editableTextMap(
            value = configuration::hosts,
            keyAdapter = TextAdapter.String,
            valueAdapter = TextAdapter.String,
            title = R.string.hosts,
            placeholder = R.string.dont_modify,
        )

        category(R.string.dns)

        val dnsDependencies: MutableList<Preference> = mutableListOf()

        val dns = selectableList(
            value = configuration.dns::enable,
            values = arrayOf(
                null,
                true,
                false,
            ),
            valuesText = arrayOf(
                R.string.dont_modify,
                R.string.force_enable,
                R.string.use_built_in,
            ),
            title = R.string.strategy,
        ) {
            listener = OnChangedListener {
                val enabled = configuration.dns.enable != false
                dnsDependencies.forEach {
                    it.enabled = enabled
                }
            }
        }

        selectableList(
            value = configuration.dns::preferH3,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.prefer_h3,
            configure = dnsDependencies::add,
        )

        editableText(
            value = configuration.dns::listen,
            adapter = NullableTextAdapter.String,
            title = R.string.listen,
            placeholder = R.string.dont_modify,
            empty = R.string.disabled,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = configuration.app::appendSystemDns,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.append_system_dns,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = configuration.dns::ipv6,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.ipv6,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = configuration.dns::useHosts,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.use_hosts,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = configuration.dns::enhancedMode,
            values = arrayOf(
                null,
                ConfigurationOverride.DnsEnhancedMode.None,
                ConfigurationOverride.DnsEnhancedMode.FakeIp,
                ConfigurationOverride.DnsEnhancedMode.Mapping,
            ),
            valuesText = arrayOf(
                R.string.dont_modify,
                R.string.disabled,
                R.string.fakeip,
                R.string.mapping,
            ),
            title = R.string.enhanced_mode,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = configuration.dns::nameServer,
            adapter = TextAdapter.String,
            title = R.string.name_server,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = configuration.dns::fallback,
            adapter = TextAdapter.String,
            title = R.string.fallback,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = configuration.dns::defaultServer,
            adapter = TextAdapter.String,
            title = R.string.default_name_server,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = configuration.dns::fakeIpFilter,
            adapter = TextAdapter.String,
            title = R.string.fakeip_filter,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = configuration.dns::fakeIPFilterMode,
            values = arrayOf(
                null,
                ConfigurationOverride.FilterMode.BlackList,
                ConfigurationOverride.FilterMode.WhiteList,
                ConfigurationOverride.FilterMode.Rule,
            ),
            valuesText = arrayOf(
                R.string.dont_modify,
                R.string.blacklist,
                R.string.whitelist,
                R.string.rule,
            ),
            title = R.string.fakeip_filter_mode,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = configuration.dns.fallbackFilter::geoIp,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.geoip_fallback,
            configure = dnsDependencies::add,
        )

        editableText(
            value = configuration.dns.fallbackFilter::geoIpCode,
            adapter = NullableTextAdapter.String,
            title = R.string.geoip_fallback_code,
            placeholder = R.string.dont_modify,
            empty = R.string.raw_cn,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = configuration.dns.fallbackFilter::domain,
            adapter = TextAdapter.String,
            title = R.string.domain_fallback,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = configuration.dns.fallbackFilter::ipcidr,
            adapter = TextAdapter.String,
            title = R.string.ipcidr_fallback,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextMap(
            value = configuration.dns::nameserverPolicy,
            keyAdapter = TextAdapter.String,
            valueAdapter = TextAdapter.String,
            title = R.string.name_server_policy,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        dns.listener?.onChanged()
    }

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        OverrideSettingsScreen(
            screenState = screen.state,
            onBackClick = { context.navigateBack() },
            onResetClick = { requestClear() },
        )
    }

    suspend fun requestResetConfirm(): Boolean {
        return context.showLiquidAlertDialog(
            title = context.getString(R.string.reset_override_settings),
            message = context.getString(R.string.reset_override_settings_message),
            positiveText = context.getString(R.string.ok),
            negativeText = context.getString(R.string.cancel),
            cancelable = true,
        ) == AlertDialogAction.Positive
    }

    fun requestClear() {
        requests.trySend(Request.ResetOverride)
    }
}
