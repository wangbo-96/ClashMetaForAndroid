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
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.kr328.clash.common.Global
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.screen.background.BackgroundSettingsUiState
import com.github.kr328.clash.design.compose.screen.background.ImageCropState
import com.github.kr328.clash.design.compose.screen.preference.MetaFeatureGeoImportType
import com.github.kr328.clash.design.compose.screen.preference.requestResetOverrideConfirm
import com.github.kr328.clash.design.model.AppAccent
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.AppInfo
import com.github.kr328.clash.design.model.AppInfoSort
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.toAppInfo
import com.github.kr328.clash.navigation.AppRoute
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.util.clashDir
import com.github.kr328.clash.util.startClashService
import com.github.kr328.clash.util.stopClashService
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

// ==================== OverrideSettings ====================

class OverrideSettingsViewModel(application: Application) : AndroidViewModel(application) {
    var configuration by mutableStateOf<ConfigurationOverride?>(null)
        private set

    private var resetRequested: Boolean = false

    init {
        viewModelScope.launch {
            configuration = withClash { queryOverride(Clash.OverrideSlot.Persist) }
        }
    }

    fun requestReset(activityContext: Context, onConfirmed: () -> Unit) {
        viewModelScope.launch {
            if (activityContext.requestResetOverrideConfirm()) {
                resetRequested = true
                onConfirmed()
            }
        }
    }

    override fun onCleared() {
        val config = configuration
        val reset = resetRequested
        if (config != null) {
            Global.launch {
                withClash {
                    if (reset) {
                        clearOverride(Clash.OverrideSlot.Persist)
                    } else {
                        patchOverride(Clash.OverrideSlot.Persist, config)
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

    private var resetRequested: Boolean = false

    init {
        viewModelScope.launch {
            configuration = withClash { queryOverride(Clash.OverrideSlot.Persist) }
        }
    }

    fun requestReset(activityContext: Context, onConfirmed: () -> Unit) {
        viewModelScope.launch {
            if (activityContext.requestResetOverrideConfirm()) {
                resetRequested = true
                onConfirmed()
            }
        }
    }

    fun importGeoFile(
        activityContext: Context,
        uri: Uri?,
        importType: MetaFeatureGeoImportType,
        onShowToast: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val cursor: Cursor? = uri?.let {
                appContext.contentResolver.query(it, null, null, null, null, null)
            }
            cursor?.use {
                if (it.moveToFirst()) {
                    val columnIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val displayName = if (columnIndex != -1) it.getString(columnIndex) else ""
                    val ext = "." + displayName.substringAfterLast(".")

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

                    withContext(Dispatchers.IO) {
                        val outputFile = File(appContext.clashDir, outputFileName)
                        appContext.contentResolver.openInputStream(uri).use { ins ->
                            FileOutputStream(outputFile).use { outs ->
                                ins?.copyTo(outs)
                            }
                        }
                    }

                    onShowToast(appContext.getString(DesignR.string.geofile_imported, displayName))
                    return@launch
                }
            }
            onShowToast(appContext.getString(DesignR.string.geofile_import_failed))
        }
    }

    override fun onCleared() {
        val config = configuration
        val reset = resetRequested
        if (config != null) {
            Global.launch {
                withClash {
                    if (reset) {
                        clearOverride(Clash.OverrideSlot.Persist)
                    } else {
                        patchOverride(Clash.OverrideSlot.Persist, config)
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
    private val selectedMutable = LinkedHashSet<String>()

    var apps by mutableStateOf<List<AppInfo>>(emptyList())
        private set

    var selectedPackages by mutableStateOf<Set<String>>(emptySet())
        private set

    var isLoading by mutableStateOf(true)
        private set

    /**
     * 完整保留原 `AccessControlMenu` 的反向语义：`filterSystemAppsChecked == !uiStore.accessControlSystemApp`。
     */
    var filterSystemAppsChecked by mutableStateOf(!uiStore.accessControlSystemApp)
        private set

    var sort by mutableStateOf(uiStore.accessControlSort)
        private set

    var reverse by mutableStateOf(uiStore.accessControlReverse)
        private set

    init {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                serviceStore.accessControlPackages
            }
            selectedMutable.clear()
            selectedMutable.addAll(saved)
            selectedPackages = selectedMutable.toSet()
            initialLoaded = true
            reloadAppsInternal()
        }
    }

    fun togglePackage(packageName: String) {
        if (!selectedMutable.add(packageName)) {
            selectedMutable.remove(packageName)
        }
        selectedPackages = selectedMutable.toSet()
    }

    fun selectAll() {
        viewModelScope.launch {
            val all = withContext(Dispatchers.Default) {
                apps.map(AppInfo::packageName)
            }
            selectedMutable.clear()
            selectedMutable.addAll(all)
            selectedPackages = selectedMutable.toSet()
        }
    }

    fun selectNone() {
        selectedMutable.clear()
        selectedPackages = emptySet()
    }

    fun selectInvert() {
        viewModelScope.launch {
            val inverted = withContext(Dispatchers.Default) {
                apps.map(AppInfo::packageName).toSet() - selectedMutable
            }
            selectedMutable.clear()
            selectedMutable.addAll(inverted)
            selectedPackages = selectedMutable.toSet()
        }
    }

    fun setFilterSystemApps(hideSystemApps: Boolean) {
        uiStore.accessControlSystemApp = !hideSystemApps
        filterSystemAppsChecked = hideSystemApps
        viewModelScope.launch { reloadAppsInternal() }
    }

    fun setSortMode(nextSort: AppInfoSort) {
        uiStore.accessControlSort = nextSort
        sort = nextSort
        viewModelScope.launch { reloadAppsInternal() }
    }

    fun setReverseOrder(nextReverse: Boolean) {
        uiStore.accessControlReverse = nextReverse
        reverse = nextReverse
        viewModelScope.launch { reloadAppsInternal() }
    }

    fun importClipboard() {
        val clipboard = appContext.getSystemService<ClipboardManager>()
        val data = clipboard?.primaryClip
        if (data != null && data.itemCount > 0) {
            val text = data.getItemAt(0).text ?: return
            val packages = text.split("\n").toSet()
            val matched = apps.map(AppInfo::packageName).intersect(packages)
            selectedMutable.clear()
            selectedMutable.addAll(matched)
            selectedPackages = selectedMutable.toSet()
        }
    }

    fun exportClipboard() {
        val clipboard = appContext.getSystemService<ClipboardManager>()
        val clip = ClipData.newPlainText("packages", selectedMutable.joinToString("\n"))
        clipboard?.setPrimaryClip(clip)
    }

    private suspend fun reloadAppsInternal() {
        isLoading = true
        val snapshotSelected = selectedMutable.toSet()
        apps = loadApps(snapshotSelected)
        isLoading = false
    }

    private suspend fun loadApps(selected: Set<String>): List<AppInfo> =
        withContext(Dispatchers.IO) {
            val isReverse = uiStore.accessControlReverse
            val currentSort = uiStore.accessControlSort
            val includeSystemApps = uiStore.accessControlSystemApp

            val base = compareByDescending<AppInfo> { it.packageName in selected }
            val comparator = if (isReverse) base.thenDescending(currentSort) else base.then(currentSort)

            val pm = appContext.packageManager
            val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)

            packages.asSequence()
                .filter { it.packageName != appContext.packageName }
                .filter { it.applicationInfo != null }
                .filter {
                    it.requestedPermissions?.contains(INTERNET) == true ||
                        it.applicationInfo!!.uid < android.os.Process.FIRST_APPLICATION_UID
                }
                .filter { includeSystemApps || !it.isSystemApp }
                .map { it.toAppInfo(pm) }
                .sortedWith(comparator)
                .toList()
        }

    private val PackageInfo.isSystemApp: Boolean
        get() = applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) != 0

    override fun onCleared() {
        if (initialLoaded) {
            val finalSelected = selectedMutable.toSet()
            Global.launch(Dispatchers.IO) {
                val changed = finalSelected != serviceStore.accessControlPackages
                serviceStore.accessControlPackages = finalSelected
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
    private val appContext: Application = application
    private val uiStore = UiStore(application)

    var uiState by mutableStateOf(captureState())
        private set

    fun refreshState() {
        uiState = captureState()
    }

    fun selectPreset(background: AppBackground) {
        AppBackgroundManager.selectBackground(appContext, background)
        refreshState()
    }

    fun selectCustomAccent(accent: AppAccent) {
        if (AppBackgroundManager.getEffectiveBackground(appContext, uiStore) != AppBackground.CustomImage) {
            return
        }
        uiStore.customImageAccent = accent
        AppBackgroundManager.selectBackground(appContext, AppBackground.CustomImage)
        refreshState()
    }

    fun selectGlassTier(tier: GlassRenderTier) {
        uiStore.liquidGlassTier = tier
        AppBackgroundManager.notifyAppearanceChanged()
        refreshState()
    }

    private fun captureState(): BackgroundSettingsUiState {
        return BackgroundSettingsUiState(
            activeBackground = AppBackgroundManager.getEffectiveBackground(appContext, uiStore),
            effectiveAccent = AppBackgroundManager.getEffectiveAccent(appContext, uiStore),
            hasCustomImage = AppBackgroundManager.hasCustomImage(appContext),
            backgroundVersion = uiStore.appBackgroundVersion,
            selectedGlassTier = uiStore.liquidGlassTier,
        )
    }
}

// ==================== BackgroundCrop ====================

class BackgroundCropViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val imageUriString: String = savedStateHandle.toRoute<AppRoute.BackgroundCrop>().imageUri

    val cropState = ImageCropState()

    var saving by mutableStateOf(false)
        private set

    var loadFailed by mutableStateOf(false)
        private set

    private var loadedSourceBitmap: Bitmap? = null

    init {
        viewModelScope.launch {
            val uri = runCatching { Uri.parse(imageUriString) }.getOrNull()
            if (uri == null) {
                loadFailed = true
                return@launch
            }
            val decoded = withContext(Dispatchers.IO) {
                AppBackgroundManager.decodeSourceImageForCrop(appContext, uri)
            }
            if (decoded == null) {
                loadFailed = true
                return@launch
            }
            loadedSourceBitmap = decoded
            val metrics = appContext.resources.displayMetrics
            val aspectRatio = metrics.widthPixels.toFloat() / metrics.heightPixels.coerceAtLeast(1).toFloat()
            cropState.setSourceBitmap(decoded, aspectRatio)
        }
    }

    fun saveCroppedResult(
        onSaved: () -> Unit,
        onError: () -> Unit,
    ) {
        if (saving) return
        viewModelScope.launch {
            saving = true
            val cropped = withContext(Dispatchers.Default) {
                cropState.renderCroppedBitmap(maxEdge = 1440)
            }
            if (cropped == null) {
                saving = false
                onError()
                return@launch
            }

            val saved = try {
                withContext(Dispatchers.IO) {
                    AppBackgroundManager.saveCustomBackground(appContext, cropped)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            } finally {
                cropped.recycle()
            }

            if (saved) {
                onSaved()
            } else {
                saving = false
                onError()
            }
        }
    }

    override fun onCleared() {
        cropState.setSourceBitmap(null, 0f)
        loadedSourceBitmap?.let { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
        loadedSourceBitmap = null
        super.onCleared()
    }
}
