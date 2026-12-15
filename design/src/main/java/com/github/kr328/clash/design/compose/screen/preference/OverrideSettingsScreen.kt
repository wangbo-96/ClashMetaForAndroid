package com.github.kr328.clash.design.compose.screen.preference

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.dialog.requestModelTextInput
import com.github.kr328.clash.design.preference.ClickablePreference
import com.github.kr328.clash.design.preference.NullableTextAdapter
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.Preference
import com.github.kr328.clash.design.preference.PreferenceScreen
import com.github.kr328.clash.design.preference.TextAdapter
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.editableText
import com.github.kr328.clash.design.preference.editableTextList
import com.github.kr328.clash.design.preference.editableTextMap
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.reflect.KMutableProperty0

private const val MASKED_SECRET_SUMMARY = "••••••"

/**
 * 弹出液态玻璃重置覆写确认对话框。
 */
suspend fun Context.requestResetOverrideConfirm(): Boolean {
    return showLiquidAlertDialog(
        title = getString(R.string.reset_override_settings),
        message = getString(R.string.reset_override_settings_message),
        positiveText = getString(R.string.ok),
        negativeText = getString(R.string.cancel),
        cancelable = true,
    ) == AlertDialogAction.Positive
}

/**
 * 包装可变配置属性，仅在值实际变更时触发防抖持久化回调，避免未修改退出时多余写盘。
 */
private fun <T> trackedProperty(
    property: KMutableProperty0<T>,
    onChanged: () -> Unit,
): KMutableProperty0<T> {
    val holder = object {
        var value: T
            get() = property.get()
            set(next) {
                if (property.get() != next) {
                    property.set(next)
                    onChanged()
                }
            }
    }
    return holder::value
}

/**
 * 带 0-65535 合法范围校验与数字键盘的端口编辑偏好项。
 */
private fun PreferenceScreen.validatedPortPreference(
    value: KMutableProperty0<Int?>,
    @StringRes title: Int,
    onConfigChanged: () -> Unit,
    configure: ClickablePreference.() -> Unit = {},
): ClickablePreference {
    val impl = clickable(title = title)
    impl.configure()

    fun formatSummary(port: Int?): CharSequence = when {
        port == null -> context.getText(R.string.dont_modify)
        port <= 0 -> context.getText(R.string.disabled)
        else -> port.toString()
    }

    launch(Dispatchers.Main) {
        var currentPort = withContext(Dispatchers.IO) { value.get() }
        impl.summary = formatSummary(currentPort)

        impl.clicked {
            this@validatedPortPreference.launch(Dispatchers.Main) {
                val initialText = when {
                    currentPort == null -> null
                    currentPort!! > 0 -> currentPort.toString()
                    else -> ""
                }
                val resultText = context.requestModelTextInput(
                    initial = initialText,
                    title = impl.title,
                    reset = context.getText(R.string.reset),
                    hint = impl.title,
                    error = context.getString(R.string.invalid_port_range),
                    validator = { candidate ->
                        candidate.isEmpty() || (candidate.toIntOrNull()?.let { it in 0..65535 } == true)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                )

                val nextPort: Int? = when {
                    resultText == null -> null
                    resultText.isEmpty() -> 0
                    else -> resultText.toIntOrNull()?.takeIf { it in 0..65535 } ?: currentPort
                }

                if (nextPort != currentPort) {
                    withContext(Dispatchers.IO) {
                        value.set(nextPort)
                    }
                    currentPort = nextPort
                    impl.summary = formatSummary(nextPort)
                    onConfigChanged()
                }
            }
        }
    }

    return impl
}

/**
 * 摘要脱敏展示（••••••）的密钥编辑偏好项，防止外部控制 API 密钥在设置列表页明文泄露。
 */
private fun PreferenceScreen.maskedSecretPreference(
    value: KMutableProperty0<String?>,
    @StringRes title: Int,
    onConfigChanged: () -> Unit,
    configure: ClickablePreference.() -> Unit = {},
): ClickablePreference {
    val impl = clickable(title = title)
    impl.configure()

    fun formatSummary(secret: String?): CharSequence = when {
        secret == null -> context.getText(R.string.dont_modify)
        secret.isEmpty() -> context.getText(R.string.default_)
        else -> MASKED_SECRET_SUMMARY
    }

    launch(Dispatchers.Main) {
        var currentSecret = withContext(Dispatchers.IO) { value.get() }
        impl.summary = formatSummary(currentSecret)

        impl.clicked {
            this@maskedSecretPreference.launch(Dispatchers.Main) {
                val nextSecret = context.requestModelTextInput(
                    initial = currentSecret,
                    title = impl.title,
                    reset = context.getText(R.string.reset),
                    hint = impl.title,
                    singleLine = true,
                )

                if (nextSecret != currentSecret) {
                    withContext(Dispatchers.IO) {
                        value.set(nextSecret)
                    }
                    currentSecret = nextSecret
                    impl.summary = formatSummary(nextSecret)
                    onConfigChanged()
                }
            }
        }
    }

    return impl
}

fun buildOverrideSettingsPreferenceState(
    scope: CoroutineScope,
    context: Context,
    configuration: ConfigurationOverride,
    onConfigChanged: () -> Unit = {},
): ComposePreferenceScreenState {
    return scope.preferenceScreen(context) {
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

        // 分组 1：代理端口与认证
        category(R.string.override_section_ports)

        validatedPortPreference(
            value = configuration::httpPort,
            title = R.string.http_port,
            onConfigChanged = onConfigChanged,
        )

        validatedPortPreference(
            value = configuration::socksPort,
            title = R.string.socks_port,
            onConfigChanged = onConfigChanged,
        )

        validatedPortPreference(
            value = configuration::redirectPort,
            title = R.string.redirect_port,
            onConfigChanged = onConfigChanged,
        )

        validatedPortPreference(
            value = configuration::tproxyPort,
            title = R.string.tproxy_port,
            onConfigChanged = onConfigChanged,
        )

        validatedPortPreference(
            value = configuration::mixedPort,
            title = R.string.mixed_port,
            onConfigChanged = onConfigChanged,
        )

        editableTextList(
            value = trackedProperty(configuration::authentication, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.authentication,
            placeholder = R.string.dont_modify,
        )

        // 分组 2：网络访问与运行行为
        category(R.string.override_section_network)

        selectableList(
            value = trackedProperty(configuration::allowLan, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.allow_lan,
        )

        selectableList(
            value = trackedProperty(configuration::ipv6, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.ipv6,
        )

        editableText(
            value = trackedProperty(configuration::bindAddress, onConfigChanged),
            adapter = NullableTextAdapter.String,
            title = R.string.bind_address,
            placeholder = R.string.dont_modify,
            empty = R.string.default_,
        )

        selectableList(
            value = trackedProperty(configuration::mode, onConfigChanged),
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
            value = trackedProperty(configuration::logLevel, onConfigChanged),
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
            value = trackedProperty(configuration::hosts, onConfigChanged),
            keyAdapter = TextAdapter.String,
            valueAdapter = TextAdapter.String,
            title = R.string.hosts,
            placeholder = R.string.dont_modify,
        )

        // 分组 3：外部控制与安全认证
        category(R.string.override_section_external_controller)

        editableText(
            value = trackedProperty(configuration::externalController, onConfigChanged),
            adapter = NullableTextAdapter.String,
            title = R.string.external_controller,
            placeholder = R.string.dont_modify,
            empty = R.string.default_,
        )

        editableText(
            value = trackedProperty(configuration::externalControllerTLS, onConfigChanged),
            adapter = NullableTextAdapter.String,
            title = R.string.external_controller_tls,
            placeholder = R.string.dont_modify,
            empty = R.string.default_,
        )

        editableTextList(
            value = trackedProperty(configuration.externalControllerCors::allowOrigins, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.allow_origins,
            placeholder = R.string.dont_modify,
        )

        selectableList(
            value = trackedProperty(configuration.externalControllerCors::allowPrivateNetwork, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.allow_private_network,
        )

        maskedSecretPreference(
            value = configuration::secret,
            title = R.string.secret,
            onConfigChanged = onConfigChanged,
        )

        // 分组 4：DNS 基础开关与模式
        category(R.string.override_section_dns_basic)

        val dnsDependencies: MutableList<Preference> = mutableListOf()

        val dns = selectableList(
            value = trackedProperty(configuration.dns::enable, onConfigChanged),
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
            value = trackedProperty(configuration.dns::preferH3, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.prefer_h3,
            configure = dnsDependencies::add,
        )

        editableText(
            value = trackedProperty(configuration.dns::listen, onConfigChanged),
            adapter = NullableTextAdapter.String,
            title = R.string.listen,
            placeholder = R.string.dont_modify,
            empty = R.string.disabled,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = trackedProperty(configuration.app::appendSystemDns, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.append_system_dns,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = trackedProperty(configuration.dns::ipv6, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.ipv6,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = trackedProperty(configuration.dns::useHosts, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.use_hosts,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = trackedProperty(configuration.dns::enhancedMode, onConfigChanged),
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

        // 分组 5：DNS 服务器与分流策略
        category(R.string.override_section_dns_servers)

        editableTextList(
            value = trackedProperty(configuration.dns::nameServer, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.name_server,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = trackedProperty(configuration.dns::fallback, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.fallback,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = trackedProperty(configuration.dns::defaultServer, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.default_name_server,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextMap(
            value = trackedProperty(configuration.dns::nameserverPolicy, onConfigChanged),
            keyAdapter = TextAdapter.String,
            valueAdapter = TextAdapter.String,
            title = R.string.name_server_policy,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        // 分组 6：Fake-IP 与回退过滤规则
        category(R.string.override_section_dns_filter)

        editableTextList(
            value = trackedProperty(configuration.dns::fakeIpFilter, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.fakeip_filter,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        selectableList(
            value = trackedProperty(configuration.dns::fakeIPFilterMode, onConfigChanged),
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
            value = trackedProperty(configuration.dns.fallbackFilter::geoIp, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.geoip_fallback,
            configure = dnsDependencies::add,
        )

        editableText(
            value = trackedProperty(configuration.dns.fallbackFilter::geoIpCode, onConfigChanged),
            adapter = NullableTextAdapter.String,
            title = R.string.geoip_fallback_code,
            placeholder = R.string.dont_modify,
            empty = R.string.raw_cn,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = trackedProperty(configuration.dns.fallbackFilter::domain, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.domain_fallback,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        editableTextList(
            value = trackedProperty(configuration.dns.fallbackFilter::ipcidr, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.ipcidr_fallback,
            placeholder = R.string.dont_modify,
            configure = dnsDependencies::add,
        )

        dns.listener?.onChanged()
    }.state
}

/**
 * 可复用的 Compose “覆写设置” 页面入口。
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
