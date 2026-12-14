package com.github.kr328.clash.ui.profile

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.kr328.clash.common.Global
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.util.grantPermissions
import com.github.kr328.clash.core.model.FetchStatus
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.components.LiquidTextInputResult
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.dialog.withLiquidModalHost
import com.github.kr328.clash.design.compose.screen.providers.ProviderItemUiState
import com.github.kr328.clash.design.dialog.ModelProgressBarConfigure
import com.github.kr328.clash.design.dialog.requestModelTextInput
import com.github.kr328.clash.design.dialog.withModelProgressBar
import com.github.kr328.clash.design.model.File
import com.github.kr328.clash.design.model.ProfileProvider
import com.github.kr328.clash.design.util.ValidatorAgeSecretKey
import com.github.kr328.clash.design.util.ValidatorAutoUpdateInterval
import com.github.kr328.clash.design.util.ValidatorFileName
import com.github.kr328.clash.design.util.ValidatorHttpUrl
import com.github.kr328.clash.design.util.ValidatorNotBlank
import com.github.kr328.clash.navigation.AppRoute
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.remote.FilesClient
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.util.fileName
import com.github.kr328.clash.util.withClash
import com.github.kr328.clash.util.withProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

// ==================== NewProfile ====================

class NewProfileViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    var providers by mutableStateOf<List<ProfileProvider>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            providers = queryProfileProviders()
        }
    }

    fun createBuiltInProfile(
        type: Profile.Type,
        onCreated: (UUID) -> Unit,
    ) {
        viewModelScope.launch {
            val name = appContext.getString(DesignR.string.new_profile)
            val uuid = withProfile { create(type, name) }
            onCreated(uuid)
        }
    }

    fun createExternalProfile(
        uri: Uri,
        initialName: String?,
        onCreated: (UUID) -> Unit,
    ) {
        viewModelScope.launch {
            val fallbackName = appContext.getString(DesignR.string.new_profile)
            val uuid = withProfile {
                create(
                    Profile.Type.External,
                    initialName ?: fallbackName,
                    uri.toString(),
                )
            }
            onCreated(uuid)
        }
    }

    fun createQrProfile(
        url: String,
        onCreated: (UUID) -> Unit,
    ) {
        viewModelScope.launch {
            val uuid = withProfile {
                create(
                    type = Profile.Type.Url,
                    name = appContext.getString(DesignR.string.new_profile),
                    source = url,
                )
            }
            onCreated(uuid)
        }
    }

    fun buildExternalAppDetailIntent(provider: ProfileProvider.External): Intent? {
        val pkg = provider.intent.component?.packageName ?: return null
        val data = Uri.fromParts("package", pkg, null)
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(data)
    }

    private suspend fun queryProfileProviders(): List<ProfileProvider> {
        return withContext(Dispatchers.IO) {
            val pm = appContext.packageManager
            val externalProviders = pm.queryIntentActivities(
                Intent(Intents.ACTION_PROVIDE_URL),
                0,
            ).map { info ->
                val activity = info.activityInfo
                val name = activity.applicationInfo.loadLabel(pm)
                val summary = activity.loadLabel(pm)
                val icon = activity.loadIcon(pm)
                val intent = Intent(Intents.ACTION_PROVIDE_URL)
                    .setComponent(ComponentName(activity.packageName, activity.name))
                ProfileProvider.External(name.toString(), summary.toString(), icon, intent)
            }

            listOf(
                ProfileProvider.File(appContext),
                ProfileProvider.Url(appContext),
                ProfileProvider.QR(appContext),
            ) + externalProviders
        }
    }
}

// ==================== Properties ====================

class PropertiesViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val route = savedStateHandle.toRoute<AppRoute.Properties>()
    val profileUuid: UUID? = runCatching { UUID.fromString(route.uuid) }.getOrNull()
    val fromCreate: Boolean = route.fromCreate

    var originalProfile by mutableStateOf<Profile?>(null)
        private set

    var profile by mutableStateOf<Profile?>(null)
        private set

    var processing by mutableStateOf(false)
        private set

    var shouldClose by mutableStateOf(false)
        private set

    private var canceledOrCleared: Boolean = false
    private var loaded: Boolean = false

    val hasUnsavedChanges: Boolean
        get() {
            val orig = originalProfile
            val cur = profile
            return orig != null && cur != null && orig != cur
        }

    init {
        val uuid = profileUuid
        if (uuid == null) {
            shouldClose = true
        } else {
            viewModelScope.launch {
                val found = withProfile { queryByUUID(uuid) }
                if (found == null) {
                    shouldClose = true
                } else {
                    originalProfile = found
                    profile = found
                    loaded = true
                }
            }
            viewModelScope.launch {
                ClashRuntimeBus.events.collect { event ->
                    if (event == ClashRuntimeEvent.ServiceRecreated) {
                        shouldClose = true
                    }
                }
            }
        }
    }

    fun onHostStopped() {
        val orig = originalProfile ?: return
        val cur = profile ?: return
        if (!canceledOrCleared && cur != orig) {
            Global.launch {
                withProfile {
                    patch(cur.uuid, cur.name, cur.source, cur.interval, cur.ageSecretKey)
                }
            }
        }
    }

    fun editName(activityContext: Context) {
        val initial = profile ?: return
        if (processing) return

        viewModelScope.launch(Dispatchers.Main) {
            val name = activityContext.requestModelTextInput(
                initial = initial.name,
                title = activityContext.getText(DesignR.string.name),
                hint = activityContext.getText(DesignR.string.properties),
                error = activityContext.getText(DesignR.string.should_not_be_blank),
                validator = ValidatorNotBlank,
            )
            val latest = profile ?: return@launch
            if (name != latest.name) {
                profile = latest.copy(name = name)
            }
        }
    }

    fun editUrl(activityContext: Context) {
        val initial = profile ?: return
        if (processing || initial.type == Profile.Type.External || initial.type == Profile.Type.File) {
            return
        }

        viewModelScope.launch(Dispatchers.Main) {
            val url = activityContext.requestModelTextInput(
                initial = initial.source,
                title = activityContext.getText(DesignR.string.url),
                hint = activityContext.getText(DesignR.string.profile_url),
                error = activityContext.getText(DesignR.string.accept_http_content),
                validator = ValidatorHttpUrl,
            )
            val latest = profile ?: return@launch
            if (url != latest.source) {
                profile = latest.copy(source = url)
            }
        }
    }

    fun editAgeSecretKey(activityContext: Context) {
        val initial = profile ?: return
        if (processing) return

        viewModelScope.launch(Dispatchers.Main) {
            val key = activityContext.requestModelTextInput(
                initial = initial.ageSecretKey ?: "",
                title = activityContext.getText(DesignR.string.age_secret_key),
                hint = activityContext.getText(DesignR.string.age_secret_key_hint),
                error = activityContext.getText(DesignR.string.age_secret_key_error),
                validator = ValidatorAgeSecretKey,
            )
            val latest = profile ?: return@launch
            val normalized = key.ifBlank { null }
            if (normalized != latest.ageSecretKey) {
                profile = latest.copy(ageSecretKey = normalized)
            }
        }
    }

    fun editInterval(activityContext: Context) {
        val initial = profile ?: return
        if (processing || initial.type == Profile.Type.File) return

        viewModelScope.launch(Dispatchers.Main) {
            var minutes = TimeUnit.MILLISECONDS.toMinutes(initial.interval)
            minutes = activityContext.requestModelTextInput(
                initial = if (minutes == 0L) "" else minutes.toString(),
                title = activityContext.getText(DesignR.string.auto_update),
                hint = activityContext.getText(DesignR.string.auto_update_minutes),
                error = activityContext.getText(DesignR.string.at_least_15_minutes),
                validator = ValidatorAutoUpdateInterval,
            ).toLongOrNull() ?: 0L

            val interval = TimeUnit.MINUTES.toMillis(minutes)
            val latest = profile ?: return@launch
            if (interval != latest.interval) {
                profile = latest.copy(interval = interval)
            }
        }
    }

    fun verifyAndCommit(
        activityContext: Context,
        onShowToast: (Int) -> Unit,
        onShowException: (Throwable) -> Unit,
        onCommitted: () -> Unit,
    ) {
        val current = profile ?: return
        if (processing) return

        viewModelScope.launch {
            when {
                current.name.isBlank() -> onShowToast(DesignR.string.empty_name)
                current.type != Profile.Type.File && current.source.isBlank() -> onShowToast(DesignR.string.invalid_url)
                else -> {
                    try {
                        withProcessing(activityContext) { updateStatus ->
                            withProfile {
                                patch(
                                    current.uuid,
                                    current.name,
                                    current.source,
                                    current.interval,
                                    current.ageSecretKey,
                                )
                                coroutineScope {
                                    commit(current.uuid) { status ->
                                        launch { updateStatus(status) }
                                    }
                                }
                            }
                        }
                        canceledOrCleared = true
                        onCommitted()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        onShowException(e)
                    }
                }
            }
        }
    }

    suspend fun requestExitWithoutSaving(activityContext: Context): Boolean {
        val confirmed = activityContext.showLiquidAlertDialog(
            title = activityContext.getString(DesignR.string.exit_without_save),
            message = activityContext.getString(DesignR.string.exit_without_save_warning),
            positiveText = activityContext.getString(DesignR.string.ok),
            negativeText = activityContext.getString(DesignR.string.cancel),
            cancelable = true,
        ) == AlertDialogAction.Positive
        if (confirmed) {
            // 立即标记已放弃编辑，避免紧随 popBackStack 触发的 ON_STOP 误调用 patch() 与 onCleared() 的 release() 竞态
            canceledOrCleared = true
        }
        return confirmed
    }

    private suspend fun withProcessing(
        activityContext: Context,
        executeTask: suspend (suspend (FetchStatus) -> Unit) -> Unit,
    ) {
        try {
            processing = true
            activityContext.withModelProgressBar {
                configure {
                    isIndeterminate = true
                    text = appContext.getString(DesignR.string.initializing)
                }
                executeTask { status ->
                    configure {
                        applyFrom(status)
                    }
                }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                processing = false
            }
        }
    }

    private fun ModelProgressBarConfigure.applyFrom(status: FetchStatus) {
        when (status.action) {
            FetchStatus.Action.FetchConfiguration -> {
                text = appContext.getString(DesignR.string.format_fetching_configuration, status.args[0])
                isIndeterminate = true
            }
            FetchStatus.Action.FetchProviders -> {
                text = appContext.getString(DesignR.string.format_fetching_provider, status.args[0])
                isIndeterminate = false
                max = status.max
                progress = status.progress
            }
            FetchStatus.Action.SubscriptionInfo -> Unit
            FetchStatus.Action.Verifying -> {
                text = appContext.getString(DesignR.string.verifying)
                isIndeterminate = false
                max = status.max
                progress = status.progress
            }
        }
    }

    override fun onCleared() {
        canceledOrCleared = true
        val uuid = profileUuid
        if (uuid != null && loaded) {
            Global.launch {
                withProfile { release(uuid) }
            }
        }
        super.onCleared()
    }
}

// ==================== Files ====================

class FilesViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val route = savedStateHandle.toRoute<AppRoute.Files>()
    private val profileUuid: UUID? = runCatching { UUID.fromString(route.uuid) }.getOrNull()
    private val rootDocId: String = route.uuid
    private val client = FilesClient(application)
    private val dirStack = ArrayDeque<String>()

    var files by mutableStateOf<List<File>>(emptyList())
        private set

    var currentInBaseDir by mutableStateOf(true)
        private set

    var configurationEditable by mutableStateOf(false)
        private set

    var currentTimeMs by mutableLongStateOf(System.currentTimeMillis())
        private set

    var shouldClose by mutableStateOf(false)
        private set

    private var elapsedTickerJob: Job? = null

    init {
        val uuid = profileUuid
        if (uuid == null) {
            shouldClose = true
        } else {
            viewModelScope.launch {
                val profile = withProfile { queryByUUID(uuid) }
                if (profile == null) {
                    shouldClose = true
                    return@launch
                }
                configurationEditable = profile.type != Profile.Type.Url
                fetchCurrentDir()
            }
        }
    }

    fun onForegroundChanged(foreground: Boolean) {
        viewModelScope.launch {
            if (profileUuid != null && !shouldClose) {
                fetchCurrentDir()
            }
        }
        if (foreground && elapsedTickerJob?.isActive != true) {
            elapsedTickerJob = viewModelScope.launch {
                while (isActive) {
                    delay(TimeUnit.MINUTES.toMillis(1))
                    currentTimeMs = System.currentTimeMillis()
                }
            }
        } else if (!foreground) {
            elapsedTickerJob?.cancel()
            elapsedTickerJob = null
        }
    }

    fun openDirectory(file: File) {
        dirStack.addLast(file.id)
        viewModelScope.launch { fetchCurrentDir() }
    }

    fun popDirectory(): Boolean {
        if (dirStack.isEmpty()) return false
        dirStack.removeLast()
        viewModelScope.launch { fetchCurrentDir() }
        return true
    }

    fun buildOpenFileIntent(file: File): Intent {
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(client.buildDocumentUri(file.id), "text/plain")
            .grantPermissions()
    }

    fun deleteFile(file: File, onError: (Throwable) -> Unit) {
        viewModelScope.launch {
            try {
                client.deleteDocument(file.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            } finally {
                fetchCurrentDir()
            }
        }
    }

    fun renameFile(activityContext: Context, file: File, onError: (Throwable) -> Unit) {
        viewModelScope.launch {
            try {
                val newName = requestFileName(activityContext, file.name) ?: return@launch
                if (newName != file.name) {
                    client.renameDocument(file.id, newName)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            } finally {
                fetchCurrentDir()
            }
        }
    }

    fun importFile(
        activityContext: Context,
        targetFile: File?,
        uri: Uri,
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                if (targetFile == null) {
                    val parentId = dirStack.lastOrNull() ?: return@launch
                    val defaultName = uri.fileName ?: "File"
                    val name = requestFileName(activityContext, defaultName) ?: return@launch
                    client.importDocument(parentId, uri, name)
                } else {
                    client.copyDocument(targetFile.id, uri)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            } finally {
                fetchCurrentDir()
            }
        }
    }

    fun exportFile(file: File, uri: Uri, onError: (Throwable) -> Unit) {
        viewModelScope.launch {
            try {
                client.copyDocument(uri, file.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            } finally {
                fetchCurrentDir()
            }
        }
    }

    private suspend fun requestFileName(activityContext: Context, initialName: String): String? {
        val title = activityContext.getString(DesignR.string.file_name)
        val error = activityContext.getString(DesignR.string.invalid_file_name)
        val okLabel = activityContext.getString(DesignR.string.ok)
        val cancelLabel = activityContext.getString(DesignR.string.cancel)

        return activityContext.withLiquidModalHost { hostState ->
            val result = hostState.requestTextInput(
                title = title,
                confirmLabel = okLabel,
                dismissLabel = cancelLabel,
                initialValue = initialName,
                label = title,
                singleLine = true,
                validator = { candidate ->
                    if (ValidatorFileName(candidate)) null else error
                },
            )
            when (result) {
                is LiquidTextInputResult.Confirmed ->
                    result.value.takeIf { ValidatorFileName(it) }
                LiquidTextInputResult.Reset,
                LiquidTextInputResult.Dismissed -> null
            }
        }
    }

    fun refresh() {
        viewModelScope.launch { fetchCurrentDir() }
    }

    private suspend fun fetchCurrentDir() {
        val documentId = dirStack.lastOrNull() ?: rootDocId
        val list = try {
            if (dirStack.isEmpty()) {
                val baseList = client.list(documentId)
                val config = baseList.firstOrNull { it.id.endsWith("config.yaml") }
                if (config == null || config.size > 0) baseList else listOf(config)
            } else {
                client.list(documentId)
            }
        } catch (_: Exception) {
            emptyList()
        }
        files = list
        currentInBaseDir = dirStack.isEmpty()
        currentTimeMs = System.currentTimeMillis()
    }

    override fun onCleared() {
        elapsedTickerJob?.cancel()
        super.onCleared()
    }
}

// ==================== Providers ====================

class ProvidersViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    var items by mutableStateOf<List<ProviderItemUiState>>(emptyList())
        private set

    var currentTimeMs by mutableLongStateOf(System.currentTimeMillis())
        private set

    private var elapsedTickerJob: Job? = null

    init {
        viewModelScope.launch {
            reloadProviders()
        }
        viewModelScope.launch {
            ClashRuntimeBus.events.collect { event ->
                if (event == ClashRuntimeEvent.ProfileLoaded) {
                    reloadProviders()
                }
            }
        }
    }

    fun onForegroundChanged(foreground: Boolean) {
        if (foreground && elapsedTickerJob?.isActive != true) {
            elapsedTickerJob = viewModelScope.launch {
                while (isActive) {
                    delay(TimeUnit.MINUTES.toMillis(1))
                    currentTimeMs = System.currentTimeMillis()
                }
            }
        } else if (!foreground) {
            elapsedTickerJob?.cancel()
            elapsedTickerJob = null
        }
    }

    fun updateItem(index: Int, onError: (String) -> Unit) {
        val current = items.getOrNull(index) ?: return
        if (current.provider.vehicleType == com.github.kr328.clash.core.model.Provider.VehicleType.Inline || current.updating) {
            return
        }

        val mutable = items.toMutableList()
        mutable[index] = current.copy(updating = true)
        items = mutable

        viewModelScope.launch {
            try {
                withClash {
                    updateProvider(current.provider.type, current.provider.name)
                }
                val now = System.currentTimeMillis()
                val updated = items.toMutableList()
                val curIdx = updated.indexOfFirst {
                    it.provider.name == current.provider.name && it.provider.type == current.provider.type
                }
                if (curIdx in updated.indices) {
                    updated[curIdx] = updated[curIdx].copy(updatedAt = now, updating = false)
                    items = updated
                }
                currentTimeMs = now
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(
                    appContext.getString(
                        DesignR.string.format_update_provider_failure,
                        current.provider.name,
                        e.message,
                    )
                )
                val updated = items.toMutableList()
                val curIdx = updated.indexOfFirst {
                    it.provider.name == current.provider.name && it.provider.type == current.provider.type
                }
                if (curIdx in updated.indices) {
                    updated[curIdx] = updated[curIdx].copy(updating = false)
                    items = updated
                }
            }
        }
    }

    fun updateAll(onError: (String) -> Unit) {
        items.indices.forEach { index ->
            val item = items[index]
            if (item.provider.vehicleType != com.github.kr328.clash.core.model.Provider.VehicleType.Inline && !item.updating) {
                updateItem(index, onError)
            }
        }
    }

    private suspend fun reloadProviders() {
        val list = try {
            withClash { queryProviders().sorted() }
        } catch (_: Exception) {
            emptyList()
        }
        items = list.map { provider ->
            ProviderItemUiState(
                provider = provider,
                updatedAt = provider.updatedAt,
                updating = false,
            )
        }
        currentTimeMs = System.currentTimeMillis()
    }

    override fun onCleared() {
        elapsedTickerJob?.cancel()
        super.onCleared()
    }
}
