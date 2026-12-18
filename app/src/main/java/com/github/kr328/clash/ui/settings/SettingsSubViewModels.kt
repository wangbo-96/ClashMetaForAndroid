package com.github.kr328.clash.ui.settings

import android.Manifest.permission.INTERNET
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.kr328.clash.common.Global
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.core.model.GeoDatabaseItem
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.dialog.withLiquidProgressDialog
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.screen.accesscontrol.AccessControlAppItem
import com.github.kr328.clash.design.compose.screen.background.BackgroundSettingsUiState
import com.github.kr328.clash.design.compose.screen.preference.MetaFeatureGeoImportType
import com.github.kr328.clash.design.compose.screen.preference.requestResetOverrideConfirm
import com.github.kr328.clash.design.model.AppInfoSort
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.util.clashDir
import com.github.kr328.clash.util.startClashService
import com.github.kr328.clash.util.stopClashService
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

// ==================== OverrideSettings ====================

class OverrideSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    var configuration by mutableStateOf<ConfigurationOverride?>(null)
        private set

    var isLoading by mutableStateOf(true)
        private set

    var loadError by mutableStateOf<String?>(null)
        private set

    private val persistMutex = Mutex()
    private var pendingSaveJob: Job? = null
    private val changeVersion = AtomicLong(0L)
    private val persistedVersion = AtomicLong(0L)
    @Volatile
    private var resetCommitted: Boolean = false

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            isLoading = true
            loadError = null
            try {
                configuration = withClash { queryOverride(Clash.OverrideSlot.Persist) }
                changeVersion.set(0L)
                persistedVersion.set(0L)
                resetCommitted = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Load override configuration failed", e)
                loadError = e.message ?: appContext.getString(DesignR.string.error)
            } finally {
                isLoading = false
            }
        }
    }

    /**
     * 任一覆写字段变更后触发 400ms 防抖落盘，并通过互斥锁与重置操作严格串行，防止退出或杀进程丢失修改。
     */
    fun notifyConfigChanged() {
        if (resetCommitted) return
        changeVersion.incrementAndGet()
        viewModelScope.launch {
            if (resetCommitted) return@launch
            pendingSaveJob?.cancel()
            pendingSaveJob = viewModelScope.launch {
                delay(400L)
                persistLatestIfNeeded()
            }
        }
    }

    private suspend fun persistLatestIfNeeded() {
        persistMutex.withLock {
            if (resetCommitted) return
            val config = configuration ?: return
            val targetVersion = changeVersion.get()
            if (targetVersion <= persistedVersion.get()) return
            try {
                withClash { patchOverride(Clash.OverrideSlot.Persist, config) }
                persistedVersion.set(targetVersion)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Persist override configuration failed", e)
            }
        }
    }

    fun requestReset(activityContext: Context, onConfirmed: () -> Unit) {
        viewModelScope.launch {
            if (!activityContext.requestResetOverrideConfirm()) return@launch
            resetCommitted = true
            pendingSaveJob?.cancel()
            pendingSaveJob = null
            try {
                // 等待可能正在执行中的保存 IPC 结束，再执行清空覆写，杜绝保存与重置竞态
                persistMutex.withLock {
                    withClash {
                        clearOverride(Clash.OverrideSlot.Persist)
                    }
                }
                onConfirmed()
            } catch (e: CancellationException) {
                resetCommitted = false
                throw e
            } catch (e: Exception) {
                resetCommitted = false
                Log.w("Clear override configuration failed", e)
            }
        }
    }

    override fun onCleared() {
        pendingSaveJob?.cancel()
        pendingSaveJob = null
        val config = configuration
        val targetVersion = changeVersion.get()
        if (!resetCommitted && config != null && targetVersion > persistedVersion.get()) {
            Global.launch {
                persistMutex.withLock {
                    if (!resetCommitted && targetVersion > persistedVersion.get()) {
                        runCatching {
                            withClash {
                                patchOverride(Clash.OverrideSlot.Persist, config)
                            }
                            persistedVersion.set(targetVersion)
                        }.onFailure { e ->
                            Log.w("Flush override configuration on cleared failed", e)
                        }
                    }
                }
            }
        }
        super.onCleared()
    }
}

// ==================== MetaFeatureSettings ====================

class MetaFeatureSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val validDatabaseExtensions = listOf(".metadb", ".db", ".dat", ".mmdb")

    var configuration by mutableStateOf<ConfigurationOverride?>(null)
        private set

    var isLoading by mutableStateOf(true)
        private set

    var loadError by mutableStateOf<String?>(null)
        private set

    var isImportingGeoFile by mutableStateOf(false)
        private set

    var geoDatabaseItems by mutableStateOf<List<GeoDatabaseItem>>(emptyList())
        private set

    var isLoadingGeoStatus by mutableStateOf(false)
        private set

    var updatingGeoTarget by mutableStateOf<String?>(null)
        private set

    private val persistMutex = Mutex()
    private var pendingSaveJob: Job? = null
    private val changeVersion = AtomicLong(0L)
    private val persistedVersion = AtomicLong(0L)
    @Volatile
    private var resetCommitted: Boolean = false

    init {
        reload()
        refreshGeoDatabaseStatus()
    }

    fun reload() {
        viewModelScope.launch {
            isLoading = true
            loadError = null
            try {
                configuration = withClash { queryOverride(Clash.OverrideSlot.Persist) }
                changeVersion.set(0L)
                persistedVersion.set(0L)
                resetCommitted = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Load meta feature configuration failed", e)
                loadError = e.message ?: appContext.getString(DesignR.string.error)
            } finally {
                isLoading = false
            }
        }
    }

    /**
     * 任一 Meta 特性字段变更后触发 400ms 防抖落盘，并与重置操作通过互斥锁串行。
     */
    fun notifyConfigChanged() {
        if (resetCommitted) return
        changeVersion.incrementAndGet()
        viewModelScope.launch {
            if (resetCommitted) return@launch
            pendingSaveJob?.cancel()
            pendingSaveJob = viewModelScope.launch {
                delay(400L)
                persistLatestIfNeeded()
            }
        }
    }

    private suspend fun persistLatestIfNeeded() {
        persistMutex.withLock {
            if (resetCommitted) return
            val config = configuration ?: return
            val targetVersion = changeVersion.get()
            if (targetVersion <= persistedVersion.get()) return
            try {
                withClash { patchOverride(Clash.OverrideSlot.Persist, config) }
                persistedVersion.set(targetVersion)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Persist meta feature configuration failed", e)
            }
        }
    }

    /**
     * 查询本地 GeoIP / GeoSite / MMDB / ASN 4 个数据库的安装状态、大小与更新时间。
     */
    fun refreshGeoDatabaseStatus() {
        viewModelScope.launch {
            isLoadingGeoStatus = true
            try {
                geoDatabaseItems = withClash { queryGeoDatabaseStatus() }.items
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeError = redactSensitiveText(e.message ?: e.javaClass.simpleName)
                Log.w("Query Geo database status failed: $safeError")
            } finally {
                isLoadingGeoStatus = false
            }
        }
    }

    /**
     * 在线更新全部或单个 Geo 数据库（target 为 "all" / "geoip" / "geosite" / "mmdb" / "asn"）。
     */
    fun updateGeoDatabases(
        target: String,
        onShowToast: (String) -> Unit,
    ) {
        if (updatingGeoTarget != null) return
        updatingGeoTarget = target

        viewModelScope.launch {
            try {
                withClash { updateGeoDatabases(target) }
                // 更新完成后立即重查本地文件大小与更新时间，刷新页面展示
                geoDatabaseItems = runCatching {
                    withClash { queryGeoDatabaseStatus() }.items
                }.getOrDefault(geoDatabaseItems)

                val message = if (target == "all") {
                    appContext.getString(DesignR.string.geo_db_update_all_success)
                } else {
                    val label = appContext.getString(resolveGeoDatabaseTitleRes(target))
                    appContext.getString(DesignR.string.geo_db_update_single_success, label)
                }
                onShowToast(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 批量更新部分成功时同样刷新本地状态，保证文件体积与更新时间真实可见
                geoDatabaseItems = runCatching {
                    withClash { queryGeoDatabaseStatus() }.items
                }.getOrDefault(geoDatabaseItems)
                val safeError = redactSensitiveText(e.message ?: e.javaClass.simpleName)
                Log.w("Update Geo databases failed (target=$target): $safeError")
                onShowToast(appContext.getString(DesignR.string.geo_db_update_failed, safeError))
            } finally {
                updatingGeoTarget = null
            }
        }
    }

    private fun resolveGeoDatabaseTitleRes(key: String): Int = when (key) {
        GeoDatabaseItem.KEY_GEOIP -> DesignR.string.geo_db_item_geoip
        GeoDatabaseItem.KEY_GEOSITE -> DesignR.string.geo_db_item_geosite
        GeoDatabaseItem.KEY_MMDB -> DesignR.string.geo_db_item_mmdb
        GeoDatabaseItem.KEY_ASN -> DesignR.string.geo_db_item_asn
        else -> DesignR.string.geo_db_category
    }

    /**
     * 仅重置本页管理的 Meta 特性与域名嗅探字段，不清空普通覆写设置（端口、DNS、模式等）。
     */
    fun requestReset(
        activityContext: Context,
        onConfirmed: () -> Unit,
        onShowToast: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val confirmed = activityContext.showLiquidAlertDialog(
                title = activityContext.getString(DesignR.string.reset_meta_feature_settings),
                message = activityContext.getString(DesignR.string.reset_meta_feature_settings_message),
                positiveText = activityContext.getString(DesignR.string.ok),
                negativeText = activityContext.getString(DesignR.string.cancel),
                cancelable = true,
            ) == AlertDialogAction.Positive
            if (!confirmed) return@launch

            resetCommitted = true
            pendingSaveJob?.cancel()
            pendingSaveJob = null
            try {
                persistMutex.withLock {
                    val latest = withClash { queryOverride(Clash.OverrideSlot.Persist) }
                    resetMetaFeatureFields(latest)
                    withClash {
                        patchOverride(Clash.OverrideSlot.Persist, latest)
                    }
                    configuration = latest
                    persistedVersion.set(changeVersion.get())
                }
                onShowToast?.invoke(appContext.getString(DesignR.string.reset_meta_feature_settings_success))
                onConfirmed()
            } catch (e: CancellationException) {
                resetCommitted = false
                throw e
            } catch (e: Exception) {
                resetCommitted = false
                Log.w("Reset meta feature configuration failed", e)
            }
        }
    }

    private fun resetMetaFeatureFields(target: ConfigurationOverride) {
        target.unifiedDelay = null
        target.geodataMode = null
        target.tcpConcurrent = null
        target.findProcessMode = null
        target.sniffer.enable = null
        target.sniffer.sniff = ConfigurationOverride.Sniff()
        target.sniffer.forceDnsMapping = null
        target.sniffer.parsePureIp = null
        target.sniffer.overrideDestination = null
        target.sniffer.forceDomain = null
        target.sniffer.skipDomain = null
        target.sniffer.skipSrcAddress = null
        target.sniffer.skipDstAddress = null
    }

    fun importGeoFile(
        activityContext: Context,
        uri: Uri?,
        importType: MetaFeatureGeoImportType,
        onShowToast: (String) -> Unit,
    ) {
        // 用户从文件选择器按返回取消时 uri 为空，直接静默返回不再误报“导入失败”
        if (uri == null || isImportingGeoFile) return

        var importJob: Job? = null
        importJob = viewModelScope.launch {
            isImportingGeoFile = true
            var tempFile: File? = null
            try {
                val (displayName, totalBytes) = withContext(Dispatchers.IO) {
                    val cursor: Cursor? = appContext.contentResolver.query(uri, null, null, null, null, null)
                    cursor?.use {
                        if (it.moveToFirst()) {
                            val nameIdx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = it.getColumnIndex(OpenableColumns.SIZE)
                            val name = if (nameIdx != -1) it.getString(nameIdx).orEmpty() else ""
                            val size = if (sizeIdx != -1 && !it.isNull(sizeIdx)) it.getLong(sizeIdx) else -1L
                            name to size
                        } else {
                            "" to -1L
                        }
                    } ?: ("" to -1L)
                }

                if (displayName.isBlank()) {
                    onShowToast(appContext.getString(DesignR.string.geofile_import_failed))
                    return@launch
                }

                val ext = if (displayName.contains('.')) {
                    "." + displayName.substringAfterLast(".").lowercase(Locale.ROOT)
                } else {
                    ""
                }

                if (!validDatabaseExtensions.contains(ext)) {
                    activityContext.showLiquidAlertDialog(
                        title = activityContext.getString(DesignR.string.geofile_unknown_db_format),
                        message = activityContext.getString(
                            DesignR.string.geofile_unknown_db_format_message,
                            validDatabaseExtensions.joinToString("/"),
                        ),
                        positiveText = activityContext.getString(DesignR.string.ok),
                    )
                    return@launch
                }

                val outputFileName = when (importType) {
                    MetaFeatureGeoImportType.GeoIp -> "geoip$ext"
                    MetaFeatureGeoImportType.GeoSite -> "geosite$ext"
                    MetaFeatureGeoImportType.Country -> "country$ext"
                    MetaFeatureGeoImportType.ASN -> "ASN$ext"
                }

                // 大文件导入全程展示可取消的液态进度弹窗，先写入临时文件再原子替换，避免中断损坏原有数据库
                activityContext.withLiquidProgressDialog(
                    title = activityContext.getString(DesignR.string.geox_importing_title),
                    cancelText = activityContext.getString(DesignR.string.cancel),
                    onCancel = { importJob?.cancel() },
                ) {
                    configure {
                        isIndeterminate = totalBytes <= 0L
                        max = 1000
                        progress = 0
                        text = displayName
                    }

                    withContext(Dispatchers.IO) {
                        val targetDir = appContext.clashDir
                        targetDir.mkdirs()
                        val outputFile = File(targetDir, outputFileName)
                        val stagingFile = File(targetDir, "$outputFileName.tmp")
                        tempFile = stagingFile

                        val input = appContext.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Unable to open geo database stream")

                        val buffer = ByteArray(16 * 1024)
                        var copiedBytes = 0L
                        var lastUiUpdateMs = 0L

                        input.use { ins ->
                            FileOutputStream(stagingFile).use { outs ->
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = ins.read(buffer)
                                    if (read < 0) break
                                    if (read == 0) continue
                                    outs.write(buffer, 0, read)
                                    copiedBytes += read

                                    if (totalBytes > 0L) {
                                        val now = SystemClock.elapsedRealtime()
                                        if (now - lastUiUpdateMs >= 80L || copiedBytes >= totalBytes) {
                                            lastUiUpdateMs = now
                                            val scaledProgress = ((copiedBytes * 1000L) / totalBytes)
                                                .toInt()
                                                .coerceIn(0, 1000)
                                            configure {
                                                isIndeterminate = false
                                                max = 1000
                                                progress = scaledProgress
                                                text = displayName
                                            }
                                        }
                                    }
                                }
                                outs.fd.sync()
                            }
                        }

                        if (outputFile.exists() && !outputFile.delete()) {
                            Log.w("Delete previous geo file failed before replace: ${outputFile.name}")
                        }
                        if (!stagingFile.renameTo(outputFile)) {
                            stagingFile.copyTo(outputFile, overwrite = true)
                            stagingFile.delete()
                        }
                        tempFile = null
                    }
                }

                onShowToast(appContext.getString(DesignR.string.geofile_imported, displayName))
                // 手动导入本地 Geo 文件成功后刷新状态列表，及时反映最新体积与修改时间
                refreshGeoDatabaseStatus()
            } catch (e: CancellationException) {
                tempFile?.delete()
                throw e
            } catch (e: Exception) {
                tempFile?.delete()
                Log.w("Import geo file failed: $importType", e)
                onShowToast(appContext.getString(DesignR.string.geofile_import_failed))
            } finally {
                isImportingGeoFile = false
            }
        }
    }

    override fun onCleared() {
        pendingSaveJob?.cancel()
        pendingSaveJob = null
        val config = configuration
        val targetVersion = changeVersion.get()
        if (!resetCommitted && config != null && targetVersion > persistedVersion.get()) {
            Global.launch {
                persistMutex.withLock {
                    if (!resetCommitted && targetVersion > persistedVersion.get()) {
                        runCatching {
                            withClash {
                                patchOverride(Clash.OverrideSlot.Persist, config)
                            }
                            persistedVersion.set(targetVersion)
                        }.onFailure { e ->
                            Log.w("Flush meta feature configuration on cleared failed", e)
                        }
                    }
                }
            }
        }
        super.onCleared()
    }
}

// ==================== AccessControl ====================

class AccessControlViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val uiStore = UiStore(application)
    private val serviceStore = ServiceStore(application)

    private var initialLoaded = false
    private var initialPersistedPackages: Set<String> = emptySet()
    private val selectedMutable = LinkedHashSet<String>()

    // 首次扫描后缓存在内存中的全量轻量元数据（不含图标），切换过滤/排序时直接内存重排
    private var allCachedApps: List<AccessControlAppItem> = emptyList()
    private var sortJob: Job? = null

    private val persistMutex = Mutex()
    private var persistJob: Job? = null

    var apps by mutableStateOf<List<AccessControlAppItem>>(emptyList())
        private set

    var selectedPackages by mutableStateOf<Set<String>>(emptySet())
        private set

    var isLoading by mutableStateOf(true)
        private set

    /**
     * 完整保留原 `AccessControlMenu` 的反向存储语义：`filterSystemAppsChecked == !uiStore.accessControlSystemApp`。
     */
    var filterSystemAppsChecked by mutableStateOf(!uiStore.accessControlSystemApp)
        private set

    var sort by mutableStateOf(uiStore.accessControlSort)
        private set

    var reverse by mutableStateOf(uiStore.accessControlReverse)
        private set

    init {
        viewModelScope.launch {
            isLoading = true
            try {
                val saved = withContext(Dispatchers.IO) {
                    serviceStore.accessControlPackages
                }
                val savedSnapshot = saved.toSet()
                initialPersistedPackages = savedSnapshot
                selectedMutable.clear()
                selectedMutable.addAll(savedSnapshot)
                selectedPackages = savedSnapshot
                initialLoaded = true

                // 仅在初始化时扫描一次 PackageManager 轻量元数据，不加载任何 Drawable 图标
                allCachedApps = scanInstalledAppsMetadata()
                apps = filterAndSortApps(
                    source = allCachedApps,
                    selected = savedSnapshot,
                    hideSystemApps = filterSystemAppsChecked,
                    currentSort = sort,
                    isReverse = reverse,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Load access control apps failed", e)
            } finally {
                isLoading = false
            }
        }
    }

    fun togglePackage(packageName: String) {
        if (!selectedMutable.add(packageName)) {
            selectedMutable.remove(packageName)
        }
        selectedPackages = selectedMutable.toSet()
        schedulePersistSelection()
    }

    fun selectAll() {
        val visibleApps = apps
        viewModelScope.launch {
            val allVisible = withContext(Dispatchers.Default) {
                visibleApps.map(AccessControlAppItem::packageName)
            }
            // 仅操作当前可见列表，避免开启“隐藏系统应用”时意外抹掉已勾选的系统应用
            selectedMutable.addAll(allVisible)
            selectedPackages = selectedMutable.toSet()
            schedulePersistSelection()
        }
    }

    fun selectNone() {
        val visiblePackages = apps.mapTo(HashSet()) { it.packageName }
        selectedMutable.removeAll(visiblePackages)
        selectedPackages = selectedMutable.toSet()
        schedulePersistSelection()
    }

    fun selectInvert() {
        val visibleApps = apps
        val selectedSnapshot = selectedMutable.toSet()
        viewModelScope.launch {
            val (toAdd, toRemove) = withContext(Dispatchers.Default) {
                val visiblePackages = visibleApps.mapTo(HashSet()) { it.packageName }
                val add = visiblePackages - selectedSnapshot
                val remove = visiblePackages.intersect(selectedSnapshot)
                add to remove
            }
            selectedMutable.removeAll(toRemove)
            selectedMutable.addAll(toAdd)
            selectedPackages = selectedMutable.toSet()
            schedulePersistSelection()
        }
    }

    fun setFilterSystemApps(hideSystemApps: Boolean) {
        uiStore.accessControlSystemApp = !hideSystemApps
        filterSystemAppsChecked = hideSystemApps
        applyFilterAndSortInMemory()
    }

    fun setSortMode(nextSort: AppInfoSort) {
        uiStore.accessControlSort = nextSort
        sort = nextSort
        applyFilterAndSortInMemory()
    }

    fun setReverseOrder(nextReverse: Boolean) {
        uiStore.accessControlReverse = nextReverse
        reverse = nextReverse
        applyFilterAndSortInMemory()
    }

    fun importClipboard(onMessage: (String) -> Unit) {
        val clipboard = appContext.getSystemService<ClipboardManager>()
        val data = clipboard?.primaryClip
        val text = if (data != null && data.itemCount > 0) {
            data.getItemAt(0).text?.toString()
        } else {
            null
        }
        val candidatePackages = text
            ?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            .orEmpty()
        val visiblePackages = apps.mapTo(HashSet()) { it.packageName }
        val matched = visiblePackages.intersect(candidatePackages)

        // 剪贴板为空或无匹配包名时保留现有勾选，绝不静默清空用户已选列表
        if (matched.isEmpty()) {
            onMessage(appContext.getString(DesignR.string.access_control_import_empty))
            return
        }

        selectedMutable.removeAll(visiblePackages)
        selectedMutable.addAll(matched)
        selectedPackages = selectedMutable.toSet()
        schedulePersistSelection()
        onMessage(appContext.getString(DesignR.string.access_control_import_success, matched.size))
    }

    fun exportClipboard(onMessage: (String) -> Unit) {
        if (selectedMutable.isEmpty()) {
            onMessage(appContext.getString(DesignR.string.access_control_export_empty))
            return
        }
        val clipboard = appContext.getSystemService<ClipboardManager>()
        val clip = ClipData.newPlainText("packages", selectedMutable.joinToString("\n"))
        clipboard?.setPrimaryClip(clip)
        onMessage(appContext.getString(DesignR.string.access_control_export_success, selectedMutable.size))
    }

    /**
     * 勾选变更后 400ms 防抖落盘，防止进程异常回收时丢失修改；
     * VPN 服务重启仍延迟到退出页面时统一执行一次，避免每次勾选都断网重连。
     */
    private fun schedulePersistSelection() {
        if (!initialLoaded) return
        val snapshot = selectedMutable.toSet()
        persistJob?.cancel()
        persistJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400L)
            persistMutex.withLock {
                if (serviceStore.accessControlPackages != snapshot) {
                    serviceStore.accessControlPackages = snapshot
                }
            }
        }
    }

    /**
     * 基于内存元数据缓存即时过滤与排序，不再重新扫描 PackageManager 或解码图标。
     */
    private fun applyFilterAndSortInMemory() {
        if (!initialLoaded) return
        val source = allCachedApps
        val selectedSnapshot = selectedMutable.toSet()
        val hideSystemApps = filterSystemAppsChecked
        val currentSort = sort
        val isReverse = reverse

        sortJob?.cancel()
        sortJob = viewModelScope.launch {
            apps = withContext(Dispatchers.Default) {
                filterAndSortApps(
                    source = source,
                    selected = selectedSnapshot,
                    hideSystemApps = hideSystemApps,
                    currentSort = currentSort,
                    isReverse = isReverse,
                )
            }
        }
    }

    private suspend fun scanInstalledAppsMetadata(): List<AccessControlAppItem> =
        withContext(Dispatchers.IO) {
            val pm = appContext.packageManager
            val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)

            packages.asSequence()
                .filter { it.packageName != appContext.packageName }
                .filter { it.applicationInfo != null }
                .filter {
                    it.requestedPermissions?.contains(INTERNET) == true ||
                        it.applicationInfo!!.uid < android.os.Process.FIRST_APPLICATION_UID
                }
                .map { pkg ->
                    val appInfo = pkg.applicationInfo!!
                    AccessControlAppItem(
                        packageName = pkg.packageName,
                        label = appInfo.loadLabel(pm).toString(),
                        installTime = pkg.firstInstallTime,
                        updateDate = pkg.lastUpdateTime,
                        isSystemApp = pkg.isSystemApp,
                    )
                }
                .toList()
        }

    private fun filterAndSortApps(
        source: List<AccessControlAppItem>,
        selected: Set<String>,
        hideSystemApps: Boolean,
        currentSort: AppInfoSort,
        isReverse: Boolean,
    ): List<AccessControlAppItem> {
        val base = compareByDescending<AccessControlAppItem> { it.packageName in selected }
        val secondary: Comparator<AccessControlAppItem> = when (currentSort) {
            AppInfoSort.Label -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            AppInfoSort.PackageName -> compareBy { it.packageName }
            AppInfoSort.InstallTime -> compareBy { it.installTime }
            AppInfoSort.UpdateTime -> compareBy { it.updateDate }
        }
        val comparator = if (isReverse) base.thenDescending(secondary) else base.then(secondary)

        return source.asSequence()
            .filter { !hideSystemApps || !it.isSystemApp }
            .sortedWith(comparator)
            .toList()
    }

    private val PackageInfo.isSystemApp: Boolean
        get() = applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) != 0

    override fun onCleared() {
        sortJob?.cancel()
        sortJob = null
        persistJob?.cancel()
        persistJob = null
        if (initialLoaded) {
            val finalSelected = selectedMutable.toSet()
            val initialSnapshot = initialPersistedPackages
            Global.launch(Dispatchers.IO) {
                val changed = finalSelected != initialSnapshot
                persistMutex.withLock {
                    if (serviceStore.accessControlPackages != finalSelected) {
                        serviceStore.accessControlPackages = finalSelected
                    }
                }
                if (Remote.broadcasts.clashRunning && changed) {
                    appContext.stopClashService()
                    while (Remote.broadcasts.clashRunning) {
                        delay(200)
                    }
                    appContext.startClashService()
                }
            }
        }
        super.onCleared()
    }
}

// ==================== BackgroundSettings ====================

class BackgroundSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val uiStore = UiStore(application)

    var uiState by mutableStateOf(captureState())
        private set

    fun selectGlassTier(tier: GlassRenderTier) {
        uiStore.liquidGlassTier = tier
        AppBackgroundManager.notifyAppearanceChanged()
        uiState = captureState()
    }

    private fun captureState(): BackgroundSettingsUiState {
        return BackgroundSettingsUiState(
            selectedGlassTier = uiStore.liquidGlassTier,
        )
    }
}
