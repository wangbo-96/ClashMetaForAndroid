package com.github.kr328.clash.ui.main

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.kr328.clash.LogcatService
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.bridge.Bridge
import com.github.kr328.clash.core.model.Proxy
import com.github.kr328.clash.core.model.ProxyGroup
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.dialog.showLiquidCustomModal
import com.github.kr328.clash.design.compose.screen.main.CurrentNodeSummary
import com.github.kr328.clash.design.compose.screen.main.LogsSummary
import com.github.kr328.clash.design.compose.screen.main.MainTab
import com.github.kr328.clash.design.compose.screen.main.MainUiState
import com.github.kr328.clash.design.compose.screen.profiles.ProfileCardUiModel
import com.github.kr328.clash.design.compose.screen.profiles.ProfileQrCodeModalContent
import com.github.kr328.clash.design.compose.screen.profiles.ProfilesUiState
import com.github.kr328.clash.design.compose.screen.profiles.generateProfileQrCodeBitmap
import com.github.kr328.clash.design.compose.screen.profiles.toCardUiModel
import com.github.kr328.clash.design.compose.screen.proxy.ProxyGroupPageUiState
import com.github.kr328.clash.design.compose.screen.proxy.ProxyUiState
import com.github.kr328.clash.design.compose.screen.proxy.snapshotProxyNodes
import com.github.kr328.clash.design.compose.screen.settings.AboutDialogSurface
import com.github.kr328.clash.design.compose.screen.settings.SettingsUiState
import com.github.kr328.clash.design.model.LogFile
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.util.AppUpdateFlow
import com.github.kr328.clash.util.AppUpdater
import com.github.kr328.clash.util.UpdateCheckResult
import com.github.kr328.clash.util.logsDir
import com.github.kr328.clash.util.startClashService
import com.github.kr328.clash.util.stopClashService
import com.github.kr328.clash.util.withClash
import com.github.kr328.clash.util.withProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 4 页签主壳统一 ViewModel（承接原 `MainActivity` 全部首页 / 代理 / 配置 / 设置页签业务状态与异步任务）：
 * - 在整个单 Activity 导航栈存活期间保活 4 个页签数据与滚动状态，从二级页返回零重载抖动；
 * - 直接订阅 [ClashRuntimeBus] 实时响应启停、配置变更、后台更新与流量/时间刷新。
 */
class MainTabViewModel(application: Application) : AndroidViewModel(application) {
    private data class ProxyGroupRawSnapshot(
        val proxies: List<Proxy>,
        val selectable: Boolean,
        val parent: ProxyState,
        val links: Map<String, ProxyState>,
    )

    private val appContext: Application = application
    val uiStore: UiStore = UiStore(application)

    var mainState by mutableStateOf(MainUiState())
        private set

    var proxyState by mutableStateOf(
        ProxyUiState(
            embeddedInMain = true,
            proxyLine = uiStore.proxyLine.coerceIn(1, 3),
            proxySort = uiStore.proxySort,
            excludeNotSelectable = uiStore.proxyExcludeNotSelectable,
        )
    )
        private set

    var profilesState by mutableStateOf(
        ProfilesUiState(
            embeddedInMain = true,
            currentTimeMillis = System.currentTimeMillis(),
        )
    )
        private set

    var settingsState by mutableStateOf(
        SettingsUiState(
            embeddedInMain = true,
            darkMode = uiStore.darkMode,
            vpnEnabled = uiStore.enableVpn,
        )
    )
        private set

    private val clashRunning: Boolean
        get() = Remote.broadcasts.clashRunning

    private var currentTunnelMode: TunnelState.Mode = TunnelState.Mode.Rule

    // 代理页运行时状态（配合 proxyGeneration 丢弃过期异步刷新）
    private val proxyJobs = SupervisorJob(viewModelScope.coroutineContext[Job])
    private val proxyReloadLock = Semaphore(10)
    private var proxyOnlineMode: Boolean = false
    private var proxyOverrideMode: TunnelState.Mode? = null
    private var proxyGroupNames: List<String> = emptyList()
    private var proxyStates: List<ProxyState> = emptyList()
    private var unorderedProxyStates: Map<String, ProxyState> = emptyMap()
    private var proxyGroupSnapshots: Array<ProxyGroupRawSnapshot?> = emptyArray()
    private var proxyGeneration: Long = 0L
    private var proxyInitialized: Boolean = false
    private var proxyNeedsSync: Boolean = false

    // 配置页运行时状态
    private var profilesByUuid: Map<UUID, Profile> = emptyMap()
    private var profilesInitialized: Boolean = false
    private var updatingAllProfiles: Boolean = false

    // 前台与更新检查运行时状态
    private var isForeground: Boolean = false
    private var initialBootstrapDone: Boolean = false
    private var checkingUpdate: Boolean = false
    private var retrySilentUpdateOnClashStart: Boolean = false
    private var autoUpdateTriggeredOnce: Boolean = false
    private var trafficTickerJob: Job? = null
    private var elapsedTickerJob: Job? = null

    init {
        viewModelScope.launch {
            bootstrapInitialData()
        }
        viewModelScope.launch {
            observeRuntimeEvents()
        }
        viewModelScope.launch {
            ClashRuntimeBus.clashRunning.collect { running ->
                mainState = mainState.copy(
                    clashRunning = running,
                    forwardedText = if (!running) 0L.trafficTotal() else mainState.forwardedText,
                )
                updateTickers()
            }
        }
    }

    private suspend fun bootstrapInitialData() {
        fetchHome()
        refreshHomeNodeSummary()
        refreshHomeLogsSummary()
        settingsState = settingsState.copy(
            appVersion = queryAppShortVersionName(),
            darkMode = uiStore.darkMode,
            vpnEnabled = uiStore.enableVpn,
        )
        fetchProfiles()
        profilesInitialized = true
        refreshProxyTab(forceRebind = true, reloadIfUnchanged = true)
        initialBootstrapDone = true

        viewModelScope.launch(Dispatchers.IO) {
            AppUpdater.cleanupOldApks(appContext)
        }
    }

    /**
     * 主壳进入前台时同步最新数据，并在首次进入满足自动检查条件时触发静默更新检查。
     */
    fun onHostStarted(
        activity: Activity,
        launchUnknownSourcesSettings: suspend (Intent) -> Unit,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        val wasForeground = isForeground
        isForeground = true
        updateTickers()

        if (!autoUpdateTriggeredOnce && AppUpdater.shouldAutoCheck(uiStore)) {
            autoUpdateTriggeredOnce = true
            viewModelScope.launch {
                runUpdateCheck(
                    activity = activity,
                    isManual = false,
                    launchUnknownSourcesSettings = launchUnknownSourcesSettings,
                    showToast = showToast,
                )
            }
        }

        if (!initialBootstrapDone || wasForeground) return

        viewModelScope.launch {
            fetchHome()
            refreshHomeNodeSummary()
            refreshHomeLogsSummary()
            refreshSettingsSummary()
            fetchProfiles()
            profilesInitialized = true

            if (mainState.currentTab == MainTab.Proxy) {
                refreshProxyTab(forceRebind = false, reloadIfUnchanged = true)
            } else {
                proxyNeedsSync = true
            }
        }
    }

    fun onHostStopped() {
        isForeground = false
        updateTickers()
    }

    /**
     * 从二级路由返回主壳时刷新摘要（如日志数、配置列表、设置项、代理同步）。
     */
    fun onReturnToMain() {
        refreshSettingsSummary()
        viewModelScope.launch {
            refreshHomeLogsSummary()
            fetchHome()
            fetchProfiles()
            if (mainState.currentTab == MainTab.Proxy && proxyNeedsSync) {
                refreshProxyTab(forceRebind = false, reloadIfUnchanged = true)
            }
        }
    }

    private fun updateTickers() {
        val shouldRunTraffic = isForeground && ClashRuntimeBus.clashRunning.value
        if (shouldRunTraffic && trafficTickerJob?.isActive != true) {
            trafficTickerJob = viewModelScope.launch {
                while (isActive) {
                    delay(TimeUnit.SECONDS.toMillis(1))
                    try {
                        val total = withClash { queryTrafficTotal() }
                        mainState = mainState.copy(forwardedText = total.trafficTotal())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Unit
                    }
                }
            }
        } else if (!shouldRunTraffic) {
            trafficTickerJob?.cancel()
            trafficTickerJob = null
        }

        if (isForeground && elapsedTickerJob?.isActive != true) {
            elapsedTickerJob = viewModelScope.launch {
                while (isActive) {
                    delay(TimeUnit.MINUTES.toMillis(1))
                    updateElapsedTimers()
                }
            }
        } else if (!isForeground) {
            elapsedTickerJob?.cancel()
            elapsedTickerJob = null
        }
    }

    private fun updateElapsedTimers() {
        mainState = mainState.copy(elapsedRefreshTick = mainState.elapsedRefreshTick + 1)
        profilesState = profilesState.copy(currentTimeMillis = System.currentTimeMillis())
    }

    private suspend fun observeRuntimeEvents() {
        ClashRuntimeBus.events.collect { event ->
            when (event) {
                ClashRuntimeEvent.ServiceRecreated,
                ClashRuntimeEvent.ClashStart,
                is ClashRuntimeEvent.ClashStop,
                ClashRuntimeEvent.ProfileLoaded,
                ClashRuntimeEvent.ProfileChanged -> {
                    fetchHome(preferOverrideMode = event == ClashRuntimeEvent.ClashStart)

                    if (event == ClashRuntimeEvent.ProfileChanged || event == ClashRuntimeEvent.ServiceRecreated) {
                        fetchProfiles()
                        profilesInitialized = true
                    }

                    refreshProxyTab(forceRebind = true, reloadIfUnchanged = true)
                    refreshHomeNodeSummary()
                }

                is ClashRuntimeEvent.ProfileUpdateCompleted -> {
                    fetchHome()
                    fetchProfiles()
                    profilesInitialized = true
                    refreshHomeNodeSummary()
                }

                is ClashRuntimeEvent.ProfileUpdateFailed -> Unit
            }
        }
    }

    /**
     * 若冷启动因未开启代理导致静默检查失败，在本次 Clash 启动后补查一次。
     */
    fun maybeRetrySilentUpdate(
        activity: Activity,
        launchUnknownSourcesSettings: suspend (Intent) -> Unit,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        if (!retrySilentUpdateOnClashStart || !AppUpdater.shouldAutoCheck(uiStore)) return
        retrySilentUpdateOnClashStart = false
        viewModelScope.launch {
            runUpdateCheck(
                activity = activity,
                isManual = false,
                launchUnknownSourcesSettings = launchUnknownSourcesSettings,
                showToast = showToast,
            )
        }
    }

    // ==================== Tab 导航与预见式返回 ====================

    fun selectTab(tab: MainTab, smoothScroll: Boolean = true) {
        val changed = mainState.currentTab != tab
        val cur = mainState
        val needsReset = cur.predictiveBack.active || cur.predictiveBack.progress != 0f
        mainState = cur.copy(
            currentTab = tab,
            tabTransitionSmooth = smoothScroll,
            tabSelectionToken = cur.tabSelectionToken + 1,
            predictiveBack = if (needsReset) {
                cur.predictiveBack.copy(
                    active = false,
                    progress = 0f,
                    snapResetToken = cur.predictiveBack.snapResetToken + 1,
                )
            } else {
                cur.predictiveBack
            },
        )

        if (!changed) return

        when (tab) {
            MainTab.Proxy -> {
                if (!proxyInitialized || proxyNeedsSync || proxyOnlineMode != clashRunning) {
                    viewModelScope.launch {
                        refreshProxyTab(forceRebind = false, reloadIfUnchanged = true)
                    }
                }
            }
            MainTab.Profiles -> {
                profilesState = profilesState.copy(currentTimeMillis = System.currentTimeMillis())
                if (!profilesInitialized) {
                    viewModelScope.launch {
                        fetchProfiles()
                        profilesInitialized = true
                    }
                }
            }
            MainTab.Home -> {
                mainState = mainState.copy(elapsedRefreshTick = mainState.elapsedRefreshTick + 1)
                viewModelScope.launch { refreshHomeLogsSummary() }
            }
            MainTab.Settings -> {
                refreshSettingsSummary()
            }
        }
    }

    fun onTabReselected(tab: MainTab) {
        when (tab) {
            MainTab.Home -> mainState = mainState.copy(scrollToTopToken = mainState.scrollToTopToken + 1)
            MainTab.Proxy -> {
                if (proxyState.groupNames.isNotEmpty()) {
                    proxyState = proxyState.copy(scrollToTopToken = proxyState.scrollToTopToken + 1)
                }
            }
            MainTab.Profiles -> {
                profilesState = profilesState.copy(scrollToTopToken = profilesState.scrollToTopToken + 1)
            }
            MainTab.Settings -> {
                settingsState = settingsState.copy(scrollToTopToken = settingsState.scrollToTopToken + 1)
            }
        }
    }

    fun updateTabPredictiveBack(progress: Float, fromLeftEdge: Boolean) {
        val cur = mainState
        mainState = cur.copy(
            predictiveBack = cur.predictiveBack.copy(
                active = true,
                progress = progress.coerceIn(0f, 1f),
                fromLeftEdge = fromLeftEdge,
            )
        )
    }

    fun cancelTabPredictiveBack() {
        val cur = mainState
        mainState = cur.copy(
            predictiveBack = cur.predictiveBack.copy(
                active = false,
                progress = 0f,
            )
        )
    }

    fun commitTabPredictiveBackToHome() {
        val cur = mainState
        mainState = cur.copy(
            predictiveBack = cur.predictiveBack.copy(
                active = false,
                progress = 0f,
                snapResetToken = cur.predictiveBack.snapResetToken + 1,
            )
        )
        selectTab(MainTab.Home, smoothScroll = true)
    }

    // ==================== 首页核心启停与模式覆写 ====================

    fun toggleClashStatus(
        launchVpnPrepare: suspend (Intent) -> Int,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        viewModelScope.launch {
            if (clashRunning) {
                appContext.stopClashService()
            } else {
                val active = withProfile { queryActive() }
                if (active == null || !active.imported) {
                    showToast(
                        appContext.getString(DesignR.string.no_profile_selected),
                        ToastDuration.Long,
                        appContext.getString(DesignR.string.profiles),
                    ) {
                        selectTab(MainTab.Profiles, smoothScroll = true)
                    }
                    return@launch
                }

                val vpnRequest = appContext.startClashService()
                try {
                    if (vpnRequest != null) {
                        val resultCode = launchVpnPrepare(vpnRequest)
                        if (resultCode == Activity.RESULT_OK) {
                            appContext.startClashService()
                        }
                    }
                } catch (_: Exception) {
                    showToast(
                        appContext.getString(DesignR.string.unable_to_start_vpn),
                        ToastDuration.Long,
                        null,
                        null,
                    )
                }
            }
        }
    }

    fun applyTunnelModeOverride(
        targetMode: TunnelState.Mode?,
        fromProxyMenu: Boolean,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        viewModelScope.launch {
            val online = clashRunning

            if (fromProxyMenu && proxyOverrideMode == targetMode) {
                proxyState = proxyState.copy(overrideMode = proxyOverrideMode)
                return@launch
            }
            if (!fromProxyMenu && targetMode != null && currentTunnelMode == targetMode) {
                if (proxyOverrideMode == targetMode || (online && proxyOverrideMode == null)) {
                    return@launch
                }
            }

            try {
                withClash {
                    if (queryOverride(Clash.OverrideSlot.Session).mode != null) {
                        clearOverride(Clash.OverrideSlot.Session)
                    }
                    val override = queryOverride(Clash.OverrideSlot.Persist)
                    override.mode = targetMode
                    patchOverride(Clash.OverrideSlot.Persist, override)
                }

                val resolvedMode = targetMode ?: withClash { queryTunnelState().mode }

                proxyOverrideMode = targetMode
                proxyState = proxyState.copy(overrideMode = targetMode)

                currentTunnelMode = resolvedMode
                mainState = mainState.copy(mode = normalizeMode(resolvedMode))

                if (online) {
                    refreshHomeNodeSummary()
                } else {
                    refreshProxyTab(forceRebind = false, reloadIfUnchanged = false)
                    refreshHomeNodeSummary()
                }

                showToast(formatModeSwitchToast(targetMode, online), ToastDuration.Short, null, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Apply tunnel mode override failed: $targetMode (online=$online)", e)
                if (fromProxyMenu) {
                    proxyState = proxyState.copy(overrideMode = proxyOverrideMode)
                }
                showToast(
                    e.message ?: appContext.getString(DesignR.string.error),
                    ToastDuration.Short,
                    null,
                    null,
                )
            }
        }
    }

    // ==================== 代理页签交互 ====================

    fun onProxyGroupSelected(groupIndex: Int, groupName: String) {
        if (uiStore.proxyLastGroup != groupName) {
            uiStore.proxyLastGroup = groupName
        }
    }

    fun onProxyToggleExcludeNotSelectable(exclude: Boolean) {
        uiStore.proxyExcludeNotSelectable = exclude
        proxyState = proxyState.copy(excludeNotSelectable = exclude)
        viewModelScope.launch {
            refreshProxyTab(forceRebind = true, reloadIfUnchanged = true)
        }
    }

    fun onProxySelectLine(line: Int) {
        val safeLine = line.coerceIn(1, 3)
        uiStore.proxyLine = safeLine
        proxyState = proxyState.copy(proxyLine = safeLine)
        reloadAllProxyGroups()
    }

    fun onProxySelectSort(sort: ProxySort) {
        uiStore.proxySort = sort
        proxyState = proxyState.copy(proxySort = sort)
        reloadAllProxyGroups()
    }

    fun onProxySelectNode(
        groupIndex: Int,
        proxyName: String,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        viewModelScope.launch {
            val groupName = proxyGroupNames.getOrNull(groupIndex) ?: return@launch
            val state = proxyStates.getOrNull(groupIndex) ?: return@launch
            val online = proxyOnlineMode

            try {
                val patched = withClash {
                    if (online) {
                        patchSelector(groupName, proxyName)
                    } else {
                        patchOfflineSelector(groupName, proxyName)
                    }
                }
                if (patched) {
                    state.now = proxyName
                    redrawProxyVisible()
                    refreshHomeNodeSummary()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Select proxy node failed: $groupName -> $proxyName (online=$online)", e)
                showToast(
                    e.message ?: appContext.getString(DesignR.string.error),
                    ToastDuration.Short,
                    null,
                    null,
                )
            }
        }
    }

    fun onProxyUrlTest(
        groupIndex: Int,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        val currentPages = proxyState.pages
        if (groupIndex !in currentPages.indices) return
        if (currentPages[groupIndex].urlTesting) return

        val groupName = proxyGroupNames.getOrNull(groupIndex) ?: return
        val generation = proxyGeneration
        val online = proxyOnlineMode

        val updatedPages = currentPages.toMutableList()
        updatedPages[groupIndex] = updatedPages[groupIndex].copy(urlTesting = true)
        proxyState = proxyState.copy(pages = updatedPages)

        viewModelScope.launch(proxyJobs) {
            var reloadSucceeded = false
            try {
                withClash {
                    if (online) {
                        healthCheck(groupName)
                    } else {
                        offlineHealthCheck(groupName)
                    }
                }
                if (generation == proxyGeneration) {
                    reloadSucceeded = reloadProxyGroup(index = groupIndex, expectedGeneration = generation)
                    if (reloadSucceeded) {
                        refreshHomeNodeSummary()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Proxy url test failed: $groupName (online=$online)", e)
                if (generation == proxyGeneration && isActive) {
                    showToast(
                        e.message ?: appContext.getString(DesignR.string.error),
                        ToastDuration.Short,
                        null,
                        null,
                    )
                }
            } finally {
                if (!reloadSucceeded && generation == proxyGeneration) {
                    withContext(NonCancellable + Dispatchers.Main.immediate) {
                        finishProxyUrlTesting(groupIndex)
                    }
                }
            }
        }
    }

    // ==================== 配置页签交互 ====================

    fun onProfileClick(
        item: ProfileCardUiModel,
        onEditProfile: (UUID) -> Unit,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        val profile = profilesByUuid[item.uuid] ?: return
        viewModelScope.launch {
            if (profile.imported) {
                withProfile { setActive(profile) }
            } else {
                showToast(
                    appContext.getString(DesignR.string.active_unsaved_tips),
                    ToastDuration.Long,
                    appContext.getString(DesignR.string.edit),
                ) {
                    onEditProfile(profile.uuid)
                }
            }
        }
    }

    fun onProfileUpdateAll(
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        if (updatingAllProfiles || profilesState.allUpdating) return
        updatingAllProfiles = true
        profilesState = profilesState.copy(allUpdating = true)

        viewModelScope.launch {
            try {
                withProfile {
                    queryAll().forEach { profile ->
                        if (profile.imported && profile.type != Profile.Type.File) {
                            update(profile.uuid)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Update all profiles failed", e)
                if (isActive) {
                    showToast(
                        e.message ?: appContext.getString(DesignR.string.error),
                        ToastDuration.Long,
                        null,
                        null,
                    )
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    updatingAllProfiles = false
                    profilesState = profilesState.copy(allUpdating = false)
                }
            }
        }
    }

    fun onProfileUpdate(item: ProfileCardUiModel) {
        val profile = profilesByUuid[item.uuid] ?: return
        viewModelScope.launch {
            withProfile { update(profile.uuid) }
        }
    }

    fun onProfileDelete(item: ProfileCardUiModel) {
        val profile = profilesByUuid[item.uuid] ?: return
        viewModelScope.launch {
            withProfile { delete(profile.uuid) }
        }
    }

    fun onProfileDuplicate(
        item: ProfileCardUiModel,
        onNavigateProperties: (UUID) -> Unit,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        val profile = profilesByUuid[item.uuid] ?: return
        viewModelScope.launch {
            try {
                val uuid = withProfile { clone(profile.uuid) }
                onNavigateProperties(uuid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Clone profile failed: ${profile.uuid}", e)
                showToast(
                    e.message ?: appContext.getString(DesignR.string.error),
                    ToastDuration.Long,
                    null,
                    null,
                )
            }
        }
    }

    fun onProfileShareQrCode(
        item: ProfileCardUiModel,
        activityContext: Context,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        val profile = profilesByUuid[item.uuid] ?: return
        if (profile.type != Profile.Type.Url || profile.source.isBlank()) return

        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                generateProfileQrCodeBitmap(profile.source, 768)
            }
            if (bitmap == null) {
                showToast(
                    appContext.getString(DesignR.string.qr_code_generation_failed),
                    ToastDuration.Long,
                    null,
                    null,
                )
                return@launch
            }

            val imageBitmap = bitmap.asImageBitmap()
            activityContext.showLiquidCustomModal(
                defaultResult = Unit,
                cancellable = true,
            ) { backdrop, finish ->
                ProfileQrCodeModalContent(
                    profileName = profile.name,
                    qrBitmap = imageBitmap,
                    backdrop = backdrop,
                    onClose = { finish(Unit) },
                )
            }
        }
    }

    // ==================== 设置页签：检查更新与关于弹窗 ====================

    fun refreshSettingsSummary() {
        settingsState = settingsState.copy(
            darkMode = uiStore.darkMode,
            vpnEnabled = uiStore.enableVpn,
        )
    }

    fun showAboutDialog(activityContext: Context) {
        viewModelScope.launch {
            val version = queryAppVersionName()
            activityContext.showLiquidCustomModal(
                defaultResult = Unit,
                cancellable = true,
            ) { backdrop, finish ->
                AboutDialogSurface(
                    versionName = version,
                    onClose = { finish(Unit) },
                    backdrop = backdrop,
                )
            }
        }
    }

    fun checkUpdateManual(
        activity: Activity,
        launchUnknownSourcesSettings: suspend (Intent) -> Unit,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        viewModelScope.launch {
            runUpdateCheck(
                activity = activity,
                isManual = true,
                launchUnknownSourcesSettings = launchUnknownSourcesSettings,
                showToast = showToast,
            )
        }
    }

    private suspend fun runUpdateCheck(
        activity: Activity,
        isManual: Boolean,
        launchUnknownSourcesSettings: suspend (Intent) -> Unit,
        showToast: (message: String, duration: ToastDuration, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    ) {
        if (checkingUpdate) {
            if (isManual) {
                showToast(
                    appContext.getString(DesignR.string.check_update_checking),
                    ToastDuration.Short,
                    null,
                    null,
                )
            }
            return
        }

        checkingUpdate = true
        try {
            if (isManual) {
                settingsState = settingsState.copy(
                    updateSummary = appContext.getString(DesignR.string.check_update_checking)
                )
            }

            val result = AppUpdater.checkForUpdate()
            uiStore.lastUpdateCheckTime = System.currentTimeMillis()
            retrySilentUpdateOnClashStart = false

            when (result) {
                is UpdateCheckResult.NewVersion -> {
                    settingsState = settingsState.copy(
                        updateSummary = appContext.getString(
                            DesignR.string.check_update_new_version_subtext,
                            result.info.versionName,
                        )
                    )

                    val shouldPrompt = isManual || uiStore.ignoredUpdateVersionCode != result.info.versionCode
                    if (shouldPrompt) {
                        AppUpdateFlow.promptAndInstallUpdate(
                            activity = activity,
                            uiStore = uiStore,
                            info = result.info,
                            launchSettingsForResult = launchUnknownSourcesSettings,
                        ) { message ->
                            showToast(message, ToastDuration.Long, null, null)
                        }
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    settingsState = settingsState.copy(
                        updateSummary = appContext.getString(DesignR.string.check_update_up_to_date)
                    )
                    if (isManual) {
                        showToast(
                            appContext.getString(DesignR.string.check_update_up_to_date),
                            ToastDuration.Short,
                            null,
                            null,
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Check app update failed (manual=$isManual)", e)
            if (isManual) {
                settingsState = settingsState.copy(
                    updateSummary = appContext.getString(DesignR.string.check_update_summary_idle)
                )
                showToast(
                    appContext.getString(DesignR.string.check_update_failed),
                    ToastDuration.Long,
                    null,
                    null,
                )
            } else if (!clashRunning) {
                retrySilentUpdateOnClashStart = true
            }
        } finally {
            checkingUpdate = false
        }
    }

    // ==================== 内部数据拉取 ====================

    private suspend fun fetchHome(preferOverrideMode: Boolean = false) {
        val running = clashRunning
        val state = try {
            withClash { queryTunnelState() }
        } catch (_: Exception) {
            TunnelState(TunnelState.Mode.Rule)
        }
        val providersCount = try {
            withClash { queryProviders().size }
        } catch (_: Exception) {
            0
        }
        val resolvedMode = if (preferOverrideMode) {
            queryEffectiveOverrideMode() ?: state.mode
        } else {
            state.mode
        }
        val activeProfile = try {
            withProfile { queryActive() }
        } catch (_: Exception) {
            null
        }

        currentTunnelMode = resolvedMode
        mainState = mainState.copy(
            clashRunning = running,
            forwardedText = if (!running) 0L.trafficTotal() else mainState.forwardedText,
            mode = normalizeMode(resolvedMode),
            providerCount = providersCount.coerceAtLeast(0),
            activeProfile = activeProfile,
            profileName = activeProfile?.name,
        )
    }

    private suspend fun fetchProfiles() {
        val profiles = try {
            withProfile { queryAll() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Query profiles failed", e)
            return
        }

        val (models, byUuid, updatable) = withContext(Dispatchers.Default) {
            Triple(
                profiles.map { it.toCardUiModel() },
                profiles.associateBy { it.uuid },
                profiles.any { it.imported && it.type != Profile.Type.File },
            )
        }

        profilesByUuid = byUuid
        profilesState = profilesState.copy(
            profiles = models,
            updatable = updatable,
            allUpdating = if (updatable) profilesState.allUpdating else false,
            currentTimeMillis = System.currentTimeMillis(),
        )
    }

    private suspend fun refreshHomeLogsSummary() {
        try {
            val savedCount = withContext(Dispatchers.IO) {
                appContext.logsDir.listFiles()?.count { LogFile.parseFromFileName(it.name) != null } ?: 0
            }
            mainState = mainState.copy(
                logsSummary = LogsSummary(
                    isRecording = LogcatService.running,
                    savedCount = savedCount,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Refresh home logs summary failed", e)
        }
    }

    private suspend fun refreshHomeNodeSummary() {
        val online = clashRunning
        if (currentTunnelMode == TunnelState.Mode.Direct) {
            mainState = mainState.copy(
                nodeSummary = CurrentNodeSummary(
                    isOffline = !online,
                    isDirectMode = true,
                )
            )
            return
        }

        try {
            val allGroupNames = withClash {
                if (online) {
                    queryProxyGroupNames(false)
                } else {
                    queryOfflineProxyGroupNames(false)
                }
            }

            if (allGroupNames.isEmpty()) {
                mainState = mainState.copy(
                    nodeSummary = CurrentNodeSummary(isOffline = !online)
                )
                return
            }

            val groupCache = HashMap<String, ProxyGroup>()
            suspend fun loadGroup(groupName: String): ProxyGroup {
                return groupCache.getOrPut(groupName) {
                    withClash {
                        if (online) {
                            queryProxyGroup(groupName, ProxySort.Default)
                        } else {
                            queryOfflineProxyGroup(groupName, ProxySort.Default)
                        }
                    }
                }
            }

            var resolvedPrimaryGroup: String? = null
            if (currentTunnelMode == TunnelState.Mode.Global && allGroupNames.contains("GLOBAL")) {
                resolvedPrimaryGroup = "GLOBAL"
            } else {
                for (name in allGroupNames) {
                    val group = loadGroup(name)
                    if (group.type == "Selector") {
                        resolvedPrimaryGroup = name
                        break
                    }
                }
            }
            val primaryGroupName = resolvedPrimaryGroup ?: allGroupNames.first()

            val groupNameSet = allGroupNames.toHashSet()
            val visited = HashSet<String>()
            var traceGroupName = primaryGroupName
            var resolvedNodeName: String? = null
            var resolvedProtocol: String? = null
            var resolvedDelay: Int? = null

            for (depth in 0 until 8) {
                if (!visited.add(traceGroupName)) break

                val group = loadGroup(traceGroupName)
                val selectedName = group.now.takeIf { it.isNotBlank() }
                    ?: group.proxies.firstOrNull()?.name
                    ?: break
                val selectedProxy = group.proxies.firstOrNull { it.name == selectedName }

                resolvedNodeName = selectedProxy?.title?.takeIf { it.isNotBlank() } ?: selectedName
                resolvedProtocol = selectedProxy?.type?.takeIf { it.isNotBlank() }
                resolvedDelay = selectedProxy?.delay

                val isNestedGroup = (selectedProxy?.isGroup == true || selectedName in groupNameSet) &&
                    selectedName !in visited
                if (isNestedGroup) {
                    traceGroupName = selectedName
                } else {
                    break
                }
            }

            mainState = mainState.copy(
                nodeSummary = CurrentNodeSummary(
                    nodeName = resolvedNodeName,
                    groupName = primaryGroupName,
                    protocolType = resolvedProtocol,
                    delayMs = resolvedDelay,
                    isOffline = !online,
                    isDirectMode = false,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Refresh home node summary failed (online=$online)", e)
        }
    }

    private suspend fun refreshProxyTab(
        forceRebind: Boolean,
        reloadIfUnchanged: Boolean,
    ) {
        val online = clashRunning
        var newOverrideMode: TunnelState.Mode? = null
        var newGroupNames: List<String> = emptyList()

        try {
            newOverrideMode = queryEffectiveOverrideMode()
            newGroupNames = withClash {
                if (online) {
                    queryProxyGroupNames(uiStore.proxyExcludeNotSelectable)
                } else {
                    queryOfflineProxyGroupNames(uiStore.proxyExcludeNotSelectable)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Refresh proxy groups failed (online=$online)", e)
        }

        proxyNeedsSync = false
        if (proxyState.isOfflineMode != !online) {
            proxyState = proxyState.copy(isOfflineMode = !online)
        }

        val needRebind = forceRebind ||
            !proxyInitialized ||
            online != proxyOnlineMode ||
            newGroupNames != proxyGroupNames

        if (needRebind) {
            proxyGeneration += 1L
            proxyJobs.cancelChildren()

            proxyOnlineMode = online
            proxyOverrideMode = newOverrideMode
            proxyGroupNames = newGroupNames
            proxyStates = List(newGroupNames.size) { ProxyState("?") }
            unorderedProxyStates = newGroupNames.indices.associate { idx ->
                newGroupNames[idx] to proxyStates[idx]
            }
            proxyGroupSnapshots = arrayOfNulls(newGroupNames.size)
            proxyInitialized = true

            val initialPosition = if (newGroupNames.isEmpty()) {
                0
            } else {
                newGroupNames.indexOf(uiStore.proxyLastGroup).coerceAtLeast(0)
            }
            proxyState = proxyState.copy(
                isOfflineMode = !online,
                overrideMode = newOverrideMode,
                groupNames = newGroupNames,
                initialGroupIndex = initialPosition,
                pages = newGroupNames.map { name -> ProxyGroupPageUiState(groupName = name) },
                proxyLine = uiStore.proxyLine.coerceIn(1, 3),
                proxySort = uiStore.proxySort,
                excludeNotSelectable = uiStore.proxyExcludeNotSelectable,
                rebindGeneration = proxyGeneration,
            )
            reloadAllProxyGroups()
            return
        }

        if (proxyOverrideMode != newOverrideMode) {
            proxyOverrideMode = newOverrideMode
            proxyState = proxyState.copy(overrideMode = newOverrideMode)
        }

        if (reloadIfUnchanged) {
            reloadAllProxyGroups()
        }
    }

    private fun reloadAllProxyGroups() {
        val generation = proxyGeneration
        for (index in proxyGroupNames.indices) {
            viewModelScope.launch(proxyJobs) {
                reloadProxyGroup(index = index, expectedGeneration = generation)
            }
        }
    }

    private suspend fun reloadProxyGroup(
        index: Int,
        expectedGeneration: Long,
    ): Boolean {
        if (expectedGeneration != proxyGeneration) return false

        val groupName = proxyGroupNames.getOrNull(index) ?: return false
        val state = proxyStates.getOrNull(index) ?: return false
        val links = unorderedProxyStates
        val online = proxyOnlineMode

        val group = try {
            proxyReloadLock.withPermit {
                if (expectedGeneration != proxyGeneration) return false
                withClash {
                    if (online) {
                        queryProxyGroup(groupName, uiStore.proxySort)
                    } else {
                        queryOfflineProxyGroup(groupName, uiStore.proxySort)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Reload proxy group failed: $groupName (online=$online)", e)
            return false
        }

        if (expectedGeneration != proxyGeneration) return false

        state.now = group.now
        val selectable = group.type == "Selector"
        val nodes = withContext(Dispatchers.Default) {
            snapshotProxyNodes(group.proxies, state, links)
        }

        if (expectedGeneration != proxyGeneration) return false
        val currentPages = proxyState.pages
        if (index !in currentPages.indices) return false

        if (index in proxyGroupSnapshots.indices) {
            proxyGroupSnapshots[index] = ProxyGroupRawSnapshot(
                proxies = group.proxies,
                selectable = selectable,
                parent = state,
                links = links,
            )
        }
        val updatedPages = currentPages.toMutableList()
        updatedPages[index] = updatedPages[index].copy(
            selectable = selectable,
            urlTesting = false,
            nodes = nodes,
        )
        proxyState = proxyState.copy(pages = updatedPages)
        return true
    }

    private fun finishProxyUrlTesting(position: Int) {
        val currentPages = proxyState.pages
        if (position !in currentPages.indices) return
        if (!currentPages[position].urlTesting) return
        val updatedPages = currentPages.toMutableList()
        updatedPages[position] = updatedPages[position].copy(urlTesting = false)
        proxyState = proxyState.copy(pages = updatedPages)
    }

    private suspend fun redrawProxyVisible() {
        val generationAtStart = proxyGeneration
        val snapshotsCopy = proxyGroupSnapshots.copyOf()
        val rebuiltNodes = withContext(Dispatchers.Default) {
            snapshotsCopy.map { snap ->
                snap?.let { snapshotProxyNodes(it.proxies, it.parent, it.links) }
            }
        }
        if (generationAtStart != proxyGeneration) return
        val currentPages = proxyState.pages
        if (currentPages.isEmpty()) return

        var changed = false
        val updatedPages = currentPages.toMutableList()
        for (index in currentPages.indices) {
            val nodes = rebuiltNodes.getOrNull(index) ?: continue
            if (updatedPages[index].nodes != nodes) {
                updatedPages[index] = updatedPages[index].copy(nodes = nodes)
                changed = true
            }
        }
        if (changed) {
            proxyState = proxyState.copy(pages = updatedPages)
        }
    }

    private suspend fun queryEffectiveOverrideMode(): TunnelState.Mode? {
        return withClash {
            queryOverride(Clash.OverrideSlot.Session).mode
                ?: queryOverride(Clash.OverrideSlot.Persist).mode
        }
    }

    private fun normalizeMode(mode: TunnelState.Mode): TunnelState.Mode {
        return when (mode) {
            TunnelState.Mode.Direct,
            TunnelState.Mode.Global,
            TunnelState.Mode.Rule -> mode
            else -> TunnelState.Mode.Rule
        }
    }

    private fun formatModeSwitchToast(targetMode: TunnelState.Mode?, online: Boolean): String {
        if (targetMode == null) {
            return appContext.getString(DesignR.string.mode_follow_profile_tips)
        }
        val modeLabel = when (targetMode) {
            TunnelState.Mode.Direct -> appContext.getString(DesignR.string.direct_mode)
            TunnelState.Mode.Global -> appContext.getString(DesignR.string.global_mode)
            else -> appContext.getString(DesignR.string.rule_mode)
        }
        return if (online) {
            appContext.getString(DesignR.string.format_mode_switched, modeLabel)
        } else {
            appContext.getString(DesignR.string.format_mode_preselected, modeLabel)
        }
    }

    private suspend fun queryAppShortVersionName(): String {
        return withContext(Dispatchers.IO) {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()
        }
    }

    private suspend fun queryAppVersionName(): String {
        return withContext(Dispatchers.IO) {
            val versionName = appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
            "$versionName\n${Bridge.nativeCoreVersion().replace("_", "-")}"
        }
    }

    override fun onCleared() {
        trafficTickerJob?.cancel()
        elapsedTickerJob?.cancel()
        proxyJobs.cancel()
        super.onCleared()
    }
}
