package com.github.kr328.clash.design.compose.screen.preference

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.core.model.GeoDatabaseItem
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassTextField
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidModalGlassPanel
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.dialog.showLiquidCustomModal
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.preference.ClickablePreference
import com.github.kr328.clash.design.preference.OnChangedListener
import com.github.kr328.clash.design.preference.Preference
import com.github.kr328.clash.design.preference.TextAdapter
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.editableTextList
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.selectableList
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.toBytesString
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import kotlin.reflect.KMutableProperty0

/**
 * Meta 特性页 GeoX 数据库导入类型。
 */
enum class MetaFeatureGeoImportType {
    GeoIp,
    GeoSite,
    Country,
    ASN,
}

private fun <T> trackedMetaProperty(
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

private fun maskAgeSecretKeySummary(secretKey: String): String {
    val trimmed = secretKey.trim()
    return if (trimmed.startsWith("AGE-SECRET-KEY-", ignoreCase = true)) {
        "AGE-SECRET-KEY-••••••••••••"
    } else {
        "••••••••••••"
    }
}

/**
 * Meta 特性页响应式偏好状态控制器：
 * 支持原地刷新 GeoIP / GeoSite / MMDB / ASN 4 个数据库的本地状态与在线更新加载态，不重置列表滚动位置。
 */
class MetaFeatureSettingsPreferenceController(
    private val context: Context,
    val state: ComposePreferenceScreenState,
    private val updateAllPreference: ClickablePreference,
    private val geoItemPreferences: Map<String, ClickablePreference>,
) {
    /**
     * 按最新 Geo 数据库状态与更新目标同步各条目副标题与禁用态。
     */
    fun syncGeoDatabaseState(
        items: List<GeoDatabaseItem>,
        isLoading: Boolean,
        updatingTarget: String?,
    ) {
        val isBusy = updatingTarget != null
        updateAllPreference.enabled = !isBusy
        updateAllPreference.summary = if (updatingTarget == "all") {
            context.getString(R.string.geo_db_updating_summary)
        } else {
            context.getString(R.string.geo_db_update_all_summary)
        }

        val itemsByKey = items.associateBy { it.key }
        for ((key, pref) in geoItemPreferences) {
            pref.enabled = !isBusy
            val item = itemsByKey[key]
            val updatingThis = updatingTarget == "all" || updatingTarget == key
            pref.summary = when {
                updatingThis -> context.getString(R.string.geo_db_updating_single_summary)
                isLoading && item == null -> context.getString(R.string.loading)
                item == null -> context.getString(R.string.geo_db_tap_to_update)
                item.exists -> formatInstalledGeoSummary(item)
                else -> formatMissingGeoSummary(item)
            }
        }
    }

    private fun formatInstalledGeoSummary(item: GeoDatabaseItem): String {
        val sizeText = item.sizeBytes.coerceAtLeast(0L).toBytesString()
        val statusLine = if (item.updatedAtMillis > 0L) {
            val timeText = Date(item.updatedAtMillis).format(
                context = context,
                includeDate = true,
                includeTime = true,
            )
            context.getString(R.string.geo_db_status_installed, item.fileName, sizeText, timeText)
        } else {
            context.getString(R.string.geo_db_status_installed_no_time, item.fileName, sizeText)
        }
        return "$statusLine\n${context.getString(R.string.geo_db_tap_to_update)}"
    }

    private fun formatMissingGeoSummary(item: GeoDatabaseItem): String {
        val statusLine = context.getString(R.string.geo_db_status_not_installed, item.fileName)
        return "$statusLine\n${context.getString(R.string.geo_db_tap_to_update)}"
    }
}

fun buildMetaFeatureSettingsPreferenceController(
    scope: CoroutineScope,
    context: Context,
    configuration: ConfigurationOverride,
    onImportGeoFile: (MetaFeatureGeoImportType) -> Unit,
    onUpdateGeoDatabase: (target: String) -> Unit,
    onCopiedToast: () -> Unit,
    onConfigChanged: () -> Unit = {},
): MetaFeatureSettingsPreferenceController {
    fun openAgeKeyHelper(hybrid: Boolean) {
        scope.launch(Dispatchers.Main) {
            context.showLiquidCustomModal(defaultResult = Unit, cancellable = true) { backdrop, finish ->
                AgeKeyHelperDialogSurface(
                    hybrid = hybrid,
                    backdrop = backdrop,
                    onCopy = { label, value ->
                        if (value.isBlank()) return@AgeKeyHelperDialogSurface
                        val data = ClipData.newPlainText(label, value)
                        context.getSystemService<ClipboardManager>()?.setPrimaryClip(data)
                        onCopiedToast()
                    },
                    onClose = { finish(Unit) },
                )
            }
        }
    }

    lateinit var updateAllPref: ClickablePreference
    val geoItemPrefs = LinkedHashMap<String, ClickablePreference>(4)

    val screenState = scope.preferenceScreen(context) {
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
                openAgeKeyHelper(hybrid = false)
            }
        }

        clickable(
            title = R.string.age_key_type_hybrid,
            summary = R.string.age_key_generate_summary,
        ) {
            clicked {
                openAgeKeyHelper(hybrid = true)
            }
        }

        category(R.string.settings)

        selectableList(
            value = trackedMetaProperty(configuration::unifiedDelay, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.unified_delay,
        )

        selectableList(
            value = trackedMetaProperty(configuration::geodataMode, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.geodata_mode,
        )

        selectableList(
            value = trackedMetaProperty(configuration::tcpConcurrent, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.tcp_concurrent,
        )

        selectableList(
            value = trackedMetaProperty(configuration::findProcessMode, onConfigChanged),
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
            value = trackedMetaProperty(configuration.sniffer::enable, onConfigChanged),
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
            value = trackedMetaProperty(configuration.sniffer.sniff.http::ports, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.sniff_http_ports,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = trackedMetaProperty(configuration.sniffer.sniff.http::overrideDestination, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.sniff_http_override_destination,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = trackedMetaProperty(configuration.sniffer.sniff.tls::ports, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.sniff_tls_ports,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = trackedMetaProperty(configuration.sniffer.sniff.tls::overrideDestination, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.sniff_tls_override_destination,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = trackedMetaProperty(configuration.sniffer.sniff.quic::ports, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.sniff_quic_ports,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = trackedMetaProperty(configuration.sniffer.sniff.quic::overrideDestination, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.sniff_quic_override_destination,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = trackedMetaProperty(configuration.sniffer::forceDnsMapping, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.force_dns_mapping,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = trackedMetaProperty(configuration.sniffer::parsePureIp, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.parse_pure_ip,
            configure = snifferDependencies::add,
        )

        selectableList(
            value = trackedMetaProperty(configuration.sniffer::overrideDestination, onConfigChanged),
            values = booleanValues,
            valuesText = booleanValuesText,
            title = R.string.override_destination,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = trackedMetaProperty(configuration.sniffer::forceDomain, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.force_domain,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = trackedMetaProperty(configuration.sniffer::skipDomain, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.skip_domain,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = trackedMetaProperty(configuration.sniffer::skipSrcAddress, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.skip_src_address,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        editableTextList(
            value = trackedMetaProperty(configuration.sniffer::skipDstAddress, onConfigChanged),
            adapter = TextAdapter.String,
            title = R.string.skip_dst_address,
            placeholder = R.string.dont_modify,
            configure = snifferDependencies::add,
        )

        sniffer.listener?.onChanged()

        category(R.string.geo_db_category)

        updateAllPref = clickable(
            title = R.string.geo_db_update_all_title,
            icon = R.drawable.ic_baseline_update,
            summary = R.string.geo_db_update_all_summary,
        ) {
            clicked {
                onUpdateGeoDatabase("all")
            }
        }

        val geoEntries = listOf(
            GeoDatabaseItem.KEY_GEOIP to R.string.geo_db_item_geoip,
            GeoDatabaseItem.KEY_GEOSITE to R.string.geo_db_item_geosite,
            GeoDatabaseItem.KEY_MMDB to R.string.geo_db_item_mmdb,
            GeoDatabaseItem.KEY_ASN to R.string.geo_db_item_asn,
        )
        for ((key, titleRes) in geoEntries) {
            geoItemPrefs[key] = clickable(
                title = titleRes,
                summary = R.string.loading,
            ) {
                clicked {
                    onUpdateGeoDatabase(key)
                }
            }
        }

        category(R.string.geox_files)

        clickable(
            title = R.string.import_geoip_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                onImportGeoFile(MetaFeatureGeoImportType.GeoIp)
            }
        }

        clickable(
            title = R.string.import_geosite_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                onImportGeoFile(MetaFeatureGeoImportType.GeoSite)
            }
        }

        clickable(
            title = R.string.import_country_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                onImportGeoFile(MetaFeatureGeoImportType.Country)
            }
        }

        clickable(
            title = R.string.import_asn_file,
            summary = R.string.press_to_import,
        ) {
            clicked {
                onImportGeoFile(MetaFeatureGeoImportType.ASN)
            }
        }
    }.state

    return MetaFeatureSettingsPreferenceController(
        context = context,
        state = screenState,
        updateAllPreference = updateAllPref,
        geoItemPreferences = geoItemPrefs,
    )
}

/**
 * 可复用的 Compose “Meta 特性设置” 页面入口。
 */
@Composable
fun MetaFeatureSettingsScreen(
    screenState: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier,
    isUpdatingGeo: Boolean = false,
) {
    val colors = ClashLiquidTheme.colors

    LiquidPreferenceScreen(
        title = stringResource(R.string.meta_features),
        state = screenState,
        onBackClick = onBackClick,
        topBarActions = {
            if (isUpdatingGeo) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(20.dp),
                )
            }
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
 * 液态玻璃 Age 密钥助手弹窗内容：
 * - 所有 Go JNI 密钥生成、私钥转公钥与格式校验均在 `Dispatchers.Default` 异步执行，不阻塞重组或主线程；
 * - 生成或非空私钥默认以脱敏摘要展示，支持按需切换明文查看/编辑。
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
    val coroutineScope = rememberCoroutineScope()

    var secretKey by remember { mutableStateOf("") }
    var publicKey by remember { mutableStateOf("") }
    var showSecretKey by remember { mutableStateOf(false) }
    var secretValid by remember { mutableStateOf(true) }
    var publicValid by remember { mutableStateOf(true) }
    var isWorking by remember { mutableStateOf(false) }

    // 私钥 JNI 校验移出重组期，在后台线程带 120ms 轻防抖异步执行
    LaunchedEffect(secretKey) {
        val candidate = secretKey
        if (candidate.isBlank()) {
            secretValid = true
            return@LaunchedEffect
        }
        delay(120L)
        secretValid = withContext(Dispatchers.Default) {
            runCatching { Clash.veritySecretKeys(candidate) }.getOrDefault(false)
        }
    }

    // 公钥 JNI 校验同样移至后台线程异步执行
    LaunchedEffect(publicKey) {
        val candidate = publicKey
        if (candidate.isBlank()) {
            publicValid = true
            return@LaunchedEffect
        }
        delay(120L)
        publicValid = withContext(Dispatchers.Default) {
            runCatching { Clash.verityPublicKeys(candidate) }.getOrDefault(false)
        }
    }

    LiquidModalGlassPanel(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .widthIn(min = 300.dp, max = 440.dp)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        shape = ContinuousRoundedCornerShape(28.dp),
        backdrop = backdrop,
        spec = LiquidGlassSpecs.Modal,
        contentModifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) { surfaceBackdrop ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(if (hybrid) R.string.age_key_type_hybrid else R.string.age_key_type_x25519),
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
                modifier = Modifier.weight(1f),
            )
            if (isWorking) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 私钥默认脱敏保护：非空且未显式展开时展示脱敏摘要，点击卡片或眼睛按钮即可切换明文编辑
        if (secretKey.isNotBlank() && !showSecretKey) {
            val maskedShape = ContinuousRoundedCornerShape(16.dp)
            val revealInteraction = remember { MutableInteractionSource() }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(maskedShape)
                        .background(colors.surfaceVariant.copy(alpha = 0.55f))
                        .border(
                            width = 1.dp,
                            color = if (secretValid) colors.cardBorder else colors.error,
                            shape = maskedShape,
                        )
                        .liquidPressHighlight(revealInteraction, maskedShape)
                        .focusable(interactionSource = revealInteraction)
                        .clickable(
                            role = Role.Button,
                            interactionSource = revealInteraction,
                            indication = null,
                            onClickLabel = stringResource(R.string.age_secret_key_reveal),
                        ) {
                            showSecretKey = true
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.age_secret_key),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = maskAgeSecretKeySummary(secretKey),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Monospace,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = stringResource(R.string.age_secret_key_reveal),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (!secretValid) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.age_secret_key_error),
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (secretKey.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val hideInteraction = remember { MutableInteractionSource() }
                        val hideShape = ContinuousRoundedCornerShape(10.dp)
                        Row(
                            modifier = Modifier
                                .clip(hideShape)
                                .clickable(
                                    role = Role.Button,
                                    interactionSource = hideInteraction,
                                    indication = null,
                                ) {
                                    showSecretKey = false
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = stringResource(R.string.age_secret_key_hide),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.age_secret_key_hide),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            )
                        }
                    }
                }
                LiquidGlassTextField(
                    value = secretKey,
                    onValueChange = { secretKey = it },
                    label = stringResource(R.string.age_secret_key),
                    isError = !secretValid,
                    supportingText = if (!secretValid) stringResource(R.string.age_secret_key_error) else null,
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_generate),
                enabled = !isWorking,
                onClick = {
                    if (isWorking) return@LiquidCapsuleButton
                    isWorking = true
                    coroutineScope.launch {
                        try {
                            val keyPair = withContext(Dispatchers.Default) {
                                runCatching {
                                    if (hybrid) {
                                        Clash.genHybridKeyPair()
                                    } else {
                                        Clash.genX25519KeyPair()
                                    }
                                }.getOrNull()
                            }
                            if (keyPair != null) {
                                secretKey = keyPair.secretKey
                                publicKey = keyPair.publicKey
                                showSecretKey = false
                            }
                        } finally {
                            isWorking = false
                        }
                    }
                },
                emphasized = true,
                backdrop = surfaceBackdrop,
                modifier = Modifier.weight(1f),
            )
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_copy),
                onClick = { onCopy("age_secret_key", secretKey) },
                enabled = secretKey.isNotBlank(),
                backdrop = surfaceBackdrop,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        LiquidGlassTextField(
            value = publicKey,
            onValueChange = { publicKey = it },
            label = stringResource(R.string.age_public_key),
            isError = !publicValid,
            supportingText = if (!publicValid) stringResource(R.string.age_public_key_error) else null,
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_to_public),
                enabled = !isWorking && secretKey.isNotBlank(),
                onClick = {
                    if (isWorking || secretKey.isBlank()) return@LiquidCapsuleButton
                    val currentSecret = secretKey
                    isWorking = true
                    coroutineScope.launch {
                        try {
                            publicKey = withContext(Dispatchers.Default) {
                                runCatching {
                                    Clash.toPublicKeys(currentSecret).firstOrNull().orEmpty()
                                }.getOrDefault("")
                            }
                        } finally {
                            isWorking = false
                        }
                    }
                },
                backdrop = surfaceBackdrop,
                modifier = Modifier.weight(1f),
            )
            LiquidCapsuleButton(
                text = stringResource(R.string.age_key_copy),
                onClick = { onCopy("age_public_key", publicKey) },
                enabled = publicKey.isNotBlank(),
                backdrop = surfaceBackdrop,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.close),
                onClick = onClose,
                emphasized = false,
                backdrop = surfaceBackdrop,
            )
        }
    }
}
