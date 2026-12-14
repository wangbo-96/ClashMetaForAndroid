package com.github.kr328.clash.design

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.dialog.showLiquidCustomModal
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.Preference
import com.github.kr328.clash.design.preference.TextAdapter
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.editableTextList
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import com.github.kr328.clash.design.ui.ToastDuration
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 可复用的 Compose “Meta 特性设置” 页面入口（供 [MetaFeatureSettingsDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 */
@Composable
fun MetaFeatureSettingsScreen(
    screenState: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidPreferenceScreen(
        title = stringResource(R.string.meta_features),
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

/**
 * 液态玻璃 Age 密钥助手弹窗内容（支持 X25519 与 MLKEM768-X25519 混合密钥生成、私钥转公钥、校验与一键复制）。
 */
@Composable
fun AgeKeyHelperDialogSurface(
    hybrid: Boolean,
    backdrop: Backdrop,
    onCopy: (label: String, value: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    var secretKey by remember { mutableStateOf("") }
    var publicKey by remember { mutableStateOf("") }

    val secretValid = remember(secretKey) {
        secretKey.isBlank() || Clash.veritySecretKeys(secretKey)
    }
    val publicValid = remember(publicKey) {
        publicKey.isBlank() || Clash.verityPublicKeys(publicKey)
    }

    Column(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .widthIn(min = 300.dp, max = 440.dp)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .clashLiquidGlass(
                shape = RoundedCornerShape(28.dp),
                backdrop = backdrop,
                spec = LiquidGlassSpecs.Modal,
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Text(
            text = stringResource(if (hybrid) R.string.age_key_type_hybrid else R.string.age_key_type_x25519),
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            ),
        )

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = secretKey,
            onValueChange = { secretKey = it },
            label = { Text(text = stringResource(R.string.age_secret_key)) },
            isError = !secretValid,
            supportingText = if (!secretValid) {
                { Text(text = stringResource(R.string.age_secret_key_error), color = colors.error) }
            } else {
                null
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.cardBorder,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                cursorColor = colors.primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_generate),
                onClick = {
                    val keyPair = if (hybrid) {
                        Clash.genHybridKeyPair()
                    } else {
                        Clash.genX25519KeyPair()
                    }
                    secretKey = keyPair.secretKey
                    publicKey = keyPair.publicKey
                },
                emphasized = true,
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
            )
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_copy),
                onClick = { onCopy("age_secret_key", secretKey) },
                enabled = secretKey.isNotBlank(),
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = publicKey,
            onValueChange = { publicKey = it },
            label = { Text(text = stringResource(R.string.age_public_key)) },
            isError = !publicValid,
            supportingText = if (!publicValid) {
                { Text(text = stringResource(R.string.age_public_key_error), color = colors.error) }
            } else {
                null
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.cardBorder,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                cursorColor = colors.primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_to_public),
                onClick = {
                    publicKey = Clash.toPublicKeys(secretKey).firstOrNull() ?: ""
                },
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
            )
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_copy),
                onClick = { onCopy("age_public_key", publicKey) },
                enabled = publicKey.isNotBlank(),
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose) {
                Text(text = stringResource(R.string.close), color = colors.textSecondary)
            }
        }
    }
}

class MetaFeatureSettingsDesign(
    context: Context,
    configuration: ConfigurationOverride,
) : Design<MetaFeatureSettingsDesign.Request>(context) {
    enum class Request {
        ResetOverride, ImportGeoIp, ImportGeoSite, ImportCountry, ImportASN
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

        category(R.string.age_key_category)

        clickable(
            title = R.string.age_key_type_x25519,
            summary = R.string.age_key_generate_summary,
        ) {
            clicked {
                requestAgeKeyHelper(hybrid = false)
            }
        }

        clickable(
            title = R.string.age_key_type_hybrid,
            summary = R.string.age_key_generate_summary,
        ) {
            clicked {
                requestAgeKeyHelper(hybrid = true)
            }
        }

        category(R.string.settings)

        selectableList(
            value = configuration::unifiedDelay,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.unified_delay,
        )

        selectableList(
            value = configuration::geodataMode,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.geodata_mode,
        )

        selectableList(
            value = configuration::tcpConcurrent,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.tcp_concurrent,
        )

        selectableList(
            value = configuration::findProcessMode,
            values = arrayOf(
                null,
                ConfigurationOverride.FindProcessMode.Off,
                ConfigurationOverride.FindProcessMode.Strict,
                ConfigurationOverride.FindProcessMode.Always,
            ),
            valuesText = arrayOf(
                R.string.dont_modify,
                R.string.off,
                R.string.strict,
                R.string.always,
            ),
            title = R.string.find_process_mode,
        )

        category(R.string.sniffer_setting)

        val snifferDependencies: MutableList<Preference> = mutableListOf()

        val sniffer = selectableList(
            value = configuration.sniffer::enable,
            values = arrayOf(
                null,
                true,
                false,
            ),
            valuesText = arrayOf(
                R.string.dont_modify,
                R.string.enabled,
                R.string.disabled,
            ),
            title = R.string.strategy,
        ) {
            listener = OnChangedListener {
                val enabled = configuration.sniffer.enable != false
                snifferDependencies.forEach {
                    it.enabled = enabled
                }
            }
        }

        editableTextList(
            value = configuration.sniffer.sniff.http::ports,
            adapter = TextAdapter.String,
            title = R.string.sniff_http_ports,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = configuration.sniffer.sniff.http::overrideDestination,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.sniff_http_override_destination,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = configuration.sniffer.sniff.tls::ports,
            adapter = TextAdapter.String,
            title = R.string.sniff_tls_ports,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = configuration.sniffer.sniff.tls::overrideDestination,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.sniff_tls_override_destination,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = configuration.sniffer.sniff.quic::ports,
            adapter = TextAdapter.String,
            title = R.string.sniff_quic_ports,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = configuration.sniffer.sniff.quic::overrideDestination,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.sniff_quic_override_destination,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = configuration.sniffer::forceDnsMapping,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.force_dns_mapping,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = configuration.sniffer::parsePureIp,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.parse_pure_ip,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = configuration.sniffer::overrideDestination,
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.override_destination,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = configuration.sniffer::forceDomain,
            adapter = TextAdapter.String,
            title = R.string.force_domain,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = configuration.sniffer::skipDomain,
            adapter = TextAdapter.String,
            title = R.string.skip_domain,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = configuration.sniffer::skipSrcAddress,
            adapter = TextAdapter.String,
            title = R.string.skip_src_address,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = configuration.sniffer::skipDstAddress,
            adapter = TextAdapter.String,
            title = R.string.skip_dst_address,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        sniffer.listener?.onChanged()

        category(R.string.geox_files)

        clickable(
            title = R.string.import_geoip_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                requests.trySend(Request.ImportGeoIp)
            }
        }

        clickable(
            title = R.string.import_geosite_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                requests.trySend(Request.ImportGeoSite)
            }
        }

        clickable(
            title = R.string.import_country_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                requests.trySend(Request.ImportCountry)
            }
        }

        clickable(
            title = R.string.import_asn_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                requests.trySend(Request.ImportASN)
            }
        }
    }

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        MetaFeatureSettingsScreen(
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

    private fun requestAgeKeyHelper(hybrid: Boolean) {
        launch(Dispatchers.Main) {
            context.showLiquidCustomModal(defaultResult = Unit, cancellable = true) { backdrop, finish ->
                AgeKeyHelperDialogSurface(
                    hybrid = hybrid,
                    backdrop = backdrop,
                    onCopy = { label, value ->
                        if (value.isBlank()) return@AgeKeyHelperDialogSurface
                        val data = ClipData.newPlainText(label, value)
                        context.getSystemService<ClipboardManager>()?.setPrimaryClip(data)
                        launch { showToast(R.string.copied, ToastDuration.Short) }
                    },
                    onClose = { finish(Unit) },
                )
            }
        }
    }

    fun requestClear() {
        requests.trySend(Request.ResetOverride)
    }
}
