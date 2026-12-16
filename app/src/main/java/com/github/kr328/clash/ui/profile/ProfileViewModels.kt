package com.github.kr328.clash.ui.profile

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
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
import com.github.kr328.clash.core.model.Provider
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.components.LiquidTextInputResult
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.dialog.withLiquidModalHost
import com.github.kr328.clash.design.compose.dialog.withLiquidProgressDialog
import com.github.kr328.clash.design.compose.screen.files.FileBreadcrumbSegment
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

// ==================== NewProfile ====================

/**
 * 解析扫码或剪贴板导入文本后得到的订阅链接与可选配置名称。
 */
data class ParsedProfileImportLink(
    val url: String,
    val name: String? = null,
)

private val SupportedImportDeepLinkSchemes = setOf("clash", "clashmeta", "mihomo")
private val UnencodedInstallUrlRegex = Regex("(?:^|&)url=(https?://.*)", RegexOption.IGNORE_CASE)
private val IllegalFileNameCharRegex = Regex("[*&%:/\\\\\\r\\n]+")

/**
 * 解析扫码或剪贴板中的订阅配置链接：
 * - 直接 `http://` / `https://` 链接原样提取；
 * - `clash://install-config?url=...&name=...`（兼容 `clashmeta://` 与 `mihomo://`）提取 `url` 与可选 `name`；
 * - 兼容部分面板未对 `url` 参数做百分号编码、导致其中夹带 `&` 查询参数的场景；
 * - 无效链接返回 `null`。
 */
fun parseProfileImportLink(raw: String): ParsedProfileImportLink? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    if (ValidatorHttpUrl(trimmed)) {
        return ParsedProfileImportLink(url = trimmed, name = null)
    }

    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme !in SupportedImportDeepLinkSchemes) return null

    val hostMatches = uri.host.equals("install-config", ignoreCase = true)
    val pathMatches = uri.path?.trim('/')?.equals("install-config", ignoreCase = true) == true
    if (!hostMatches && !pathMatches) return null

    val encodedQuery = uri.encodedQuery.orEmpty()
    val unencodedMatch = UnencodedInstallUrlRegex.find(encodedQuery)
    val extractedUrl = if (unencodedMatch != null) {
        // 兼容未编码的 url=https://a.com/sub?a=1&b=2&name=Airport，截断尾部 &name= 参数
        val candidate = unencodedMatch.groupValues[1]
        val nameMarkerIndex = candidate.indexOf("&name=", ignoreCase = true)
        if (nameMarkerIndex >= 0) {
            candidate.substring(0, nameMarkerIndex).trim()
        } else {
            candidate.trim()
        }
    } else {
        uri.getQueryParameter("url")?.trim().orEmpty()
    }

    if (!ValidatorHttpUrl(extractedUrl)) return null

    val extractedName = uri.getQueryParameter("name")
        ?.trim()
        ?.takeIf { it.isNotBlank() }

    return ParsedProfileImportLink(
        url = extractedUrl,
        name = extractedName,
    )
}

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
        name: String? = null,
        onCreated: (UUID) -> Unit,
    ) {
        val parsed = parseProfileImportLink(url)
        val resolvedUrl = parsed?.url ?: url.trim()
        val resolvedName = name?.trim()?.takeIf { it.isNotBlank() }
            ?: parsed?.name?.takeIf { it.isNotBlank() }
            ?: appContext.getString(DesignR.string.new_profile)

        viewModelScope.launch {
            val uuid = withProfile {
                create(
                    type = Profile.Type.Url,
                    name = resolvedName,
                    source = resolvedUrl,
                )
            }
            onCreated(uuid)
        }
    }

    fun buildExternalAppDetailIntent(provider: ProfileProvider.External): Intent? {
        return buildExternalProviderDetailIntent(provider)
    }

    private suspend fun queryProfileProviders(): List<ProfileProvider> {
        val externalProviders = queryExternalProfileProviders(appContext)
        return listOf(
            ProfileProvider.File(appContext),
            ProfileProvider.Url(appContext),
            ProfileProvider.QR(appContext),
        ) + externalProviders
    }
}

/**
 * 构造外部配置提供方在系统设置中的应用详情跳转 Intent。
 */
fun buildExternalProviderDetailIntent(provider: ProfileProvider.External): Intent? {
    val pkg = provider.intent.component?.packageName ?: return null
    val data = Uri.fromParts("package", pkg, null)
    return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(data)
}

/**
 * 在 IO 线程查询支持 `Intents.ACTION_PROVIDE_URL` 的外部配置提供方列表（供主壳配置菜单与独立新建页共享）。
 */
suspend fun queryExternalProfileProviders(context: Context): List<ProfileProvider.External> {
    return withContext(Dispatchers.IO) {
        val pm = context.packageManager
        pm.queryIntentActivities(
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
    private var visitedFiles: Boolean = false

    val hasUnsavedChanges: Boolean
        get() {
            val orig = originalProfile
            val cur = profile
            val fieldChanged = orig != null && cur != null && orig != cur
            // 新建未提交配置（如扫码/外部导入）或进入文件管理改过配置时，按返回同样需要二次确认避免误丢数据
            return fieldChanged || (loaded && (fromCreate || visitedFiles))
        }

    fun markFilesVisited() {
        visitedFiles = true
    }

    init {
        val uuid = profileUuid
        if (uuid == null) {
            shouldClose = true
        } else {
            viewModelScope.launch {
                val found = try {
                    withProfile { queryByUUID(uuid) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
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
                hint = activityContext.getText(DesignR.string.profile_name),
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
            var runningJob: Job? = null
            var userCancelled = false
            activityContext.withLiquidProgressDialog(
                cancelText = activityContext.getString(DesignR.string.cancel),
                onCancel = {
                    userCancelled = true
                    runningJob?.cancel()
                },
            ) {
                configure {
                    isIndeterminate = true
                    text = appContext.getString(DesignR.string.initializing)
                }
                coroutineScope {
                    if (userCancelled) {
                        throw CancellationException("Commit cancelled")
                    }
                    val job = launch {
                        executeTask { status ->
                            configure {
                                applyFrom(status)
                            }
                        }
                    }
                    runningJob = job
                    if (userCancelled) {
                        job.cancel()
                    }
                    job.join()
                    // 用户主动取消子任务时 job.join() 会正常返回，必须显式抛出 CancellationException 避免误触发 onCommitted()
                    if (userCancelled || job.isCancelled) {
                        throw CancellationException("Commit cancelled")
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
    private val rootSegment = FileBreadcrumbSegment(
        id = rootDocId,
        name = application.getString(DesignR.string.files_root_dir),
    )
    private val client = FilesClient(application)
    private val dirStack = ArrayDeque<FileBreadcrumbSegment>()

    var files by mutableStateOf<List<File>>(emptyList())
        private set

    var breadcrumbs by mutableStateOf<List<FileBreadcrumbSegment>>(listOf(rootSegment))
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
                val profile = try {
                    withProfile { queryByUUID(uuid) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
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
        dirStack.addLast(FileBreadcrumbSegment(id = file.id, name = file.name))
        syncBreadcrumbs()
        viewModelScope.launch { fetchCurrentDir() }
    }

    fun popDirectory(): Boolean {
        if (dirStack.isEmpty()) return false
        dirStack.removeLast()
        syncBreadcrumbs()
        viewModelScope.launch { fetchCurrentDir() }
        return true
    }

    /**
     * 通过顶部面包屑一键跳转至任意上级目录（`index == 0` 回到配置根目录）。
     */
    fun navigateToBreadcrumb(index: Int) {
        if (index < 0 || index > dirStack.size) return
        if (index == dirStack.size) return
        while (dirStack.size > index) {
            dirStack.removeLast()
        }
        syncBreadcrumbs()
        viewModelScope.launch { fetchCurrentDir() }
    }

    private fun syncBreadcrumbs() {
        breadcrumbs = buildList(dirStack.size + 1) {
            add(rootSegment)
            addAll(dirStack)
        }
    }

    fun buildOpenFileIntent(file: File): Intent {
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(client.buildDocumentUri(file.id), "text/plain")
            .grantPermissions()
    }

    fun deleteFile(
        activityContext: Context,
        file: File,
        onSuccess: (String) -> Unit = {},
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            val messageRes = if (file.isDirectory) {
                DesignR.string.delete_directory_message
            } else {
                DesignR.string.delete_file_message
            }
            val confirmed = activityContext.showLiquidAlertDialog(
                title = activityContext.getString(DesignR.string.delete_file_title),
                message = activityContext.getString(messageRes, file.name),
                positiveText = activityContext.getString(DesignR.string.delete),
                negativeText = activityContext.getString(DesignR.string.cancel),
                cancelable = true,
            ) == AlertDialogAction.Positive
            if (!confirmed) return@launch

            try {
                client.deleteDocument(file.id)
                onSuccess(appContext.getString(DesignR.string.file_deleted_toast, file.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            } finally {
                fetchCurrentDir()
            }
        }
    }

    fun renameFile(
        activityContext: Context,
        file: File,
        onSuccess: (String) -> Unit = {},
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val newName = requestFileName(activityContext, file.name) ?: return@launch
                if (newName != file.name) {
                    client.renameDocument(file.id, newName)
                    onSuccess(appContext.getString(DesignR.string.file_renamed_toast, newName))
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
        onSuccess: (String) -> Unit = {},
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                if (targetFile == null) {
                    val parentId = dirStack.lastOrNull()?.id ?: return@launch
                    val defaultName = resolveImportedFileName(uri)
                    val name = requestFileName(activityContext, defaultName) ?: return@launch
                    client.importDocument(parentId, uri, name)
                    onSuccess(appContext.getString(DesignR.string.file_imported_toast, name))
                } else {
                    client.copyDocument(targetFile.id, uri)
                    onSuccess(appContext.getString(DesignR.string.file_imported_toast, targetFile.name))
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

    fun exportFile(
        file: File,
        uri: Uri,
        onSuccess: (String) -> Unit = {},
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                client.copyDocument(uri, file.id)
                onSuccess(appContext.getString(DesignR.string.file_exported))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            } finally {
                fetchCurrentDir()
            }
        }
    }

    /**
     * 在 IO 线程优先查询 SAF `OpenableColumns.DISPLAY_NAME` 获取真实文件名，并清洗 `%`/`:`/`/` 等非法字符，
     * 避免 Android 下载目录的 `msf%3A...` 原始路径直接触发文件名校验失败。
     */
    private suspend fun resolveImportedFileName(uri: Uri): String = withContext(Dispatchers.IO) {
        val displayName = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    cursor.getString(nameIndex)
                } else {
                    null
                }
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }

        val rawName = displayName
            ?: uri.fileName?.let { runCatching { Uri.decode(it) }.getOrDefault(it) }
            ?: "file"

        sanitizeImportedFileName(rawName)
    }

    private fun sanitizeImportedFileName(rawName: String): String {
        val baseName = rawName.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = baseName
            .replace(IllegalFileNameCharRegex, "_")
            .trim()
            .trim('.')
        return if (cleaned.isNotBlank() && ValidatorFileName(cleaned)) {
            cleaned
        } else {
            "file"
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
        val documentId = dirStack.lastOrNull()?.id ?: rootDocId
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
        syncBreadcrumbs()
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
        if (current.provider.vehicleType == Provider.VehicleType.Inline || current.updating) {
            return
        }

        updateProviderState(current.provider) { it.copy(updating = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                withClash {
                    updateProvider(current.provider.type, current.provider.name)
                }
                val now = System.currentTimeMillis()
                updateProviderState(current.provider) {
                    it.copy(updatedAt = now, updating = false, errorMessage = null)
                }
                currentTimeMs = now
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = e.message?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(DesignR.string.error)
                updateProviderState(current.provider) {
                    it.copy(updating = false, errorMessage = reason)
                }
                onError(
                    appContext.getString(
                        DesignR.string.format_update_provider_failure,
                        current.provider.name,
                        reason,
                    )
                )
            }
        }
    }

    /**
     * 并发更新全部非内联外部资源：每条失败原因持久保留在对应卡片上不清空，
     * 并在全部结束后汇总提示成功与失败数量。
     */
    fun updateAll(
        onSummary: (String) -> Unit = {},
        onError: (String) -> Unit,
    ) {
        val targets = items.filter {
            it.provider.vehicleType != Provider.VehicleType.Inline && !it.updating
        }.map { it.provider }
        if (targets.isEmpty()) return

        targets.forEach { target ->
            updateProviderState(target) { it.copy(updating = true, errorMessage = null) }
        }

        viewModelScope.launch {
            val failures = coroutineScope {
                targets.map { target ->
                    async {
                        try {
                            withClash {
                                updateProvider(target.type, target.name)
                            }
                            val now = System.currentTimeMillis()
                            updateProviderState(target) {
                                it.copy(updatedAt = now, updating = false, errorMessage = null)
                            }
                            currentTimeMs = now
                            null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val reason = e.message?.takeIf { it.isNotBlank() }
                                ?: appContext.getString(DesignR.string.error)
                            updateProviderState(target) {
                                it.copy(updating = false, errorMessage = reason)
                            }
                            target.name to reason
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            val failureCount = failures.size
            val successCount = targets.size - failureCount
            if (failureCount == 0) {
                onSummary(
                    appContext.getString(
                        DesignR.string.providers_update_all_success,
                        successCount,
                    )
                )
            } else {
                val summary = appContext.getString(
                    DesignR.string.providers_update_all_summary,
                    successCount,
                    failureCount,
                )
                val details = failures.joinToString("\n") { (name, reason) ->
                    appContext.getString(DesignR.string.format_update_provider_failure, name, reason)
                }
                onError("$summary\n$details")
            }
        }
    }

    private fun updateProviderState(
        target: Provider,
        transform: (ProviderItemUiState) -> ProviderItemUiState,
    ) {
        val updated = items.toMutableList()
        val curIdx = updated.indexOfFirst {
            it.provider.name == target.name && it.provider.type == target.type
        }
        if (curIdx in updated.indices) {
            updated[curIdx] = transform(updated[curIdx])
            items = updated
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
                errorMessage = null,
            )
        }
        currentTimeMs = System.currentTimeMillis()
    }

    override fun onCleared() {
        elapsedTickerJob?.cancel()
        super.onCleared()
    }
}
