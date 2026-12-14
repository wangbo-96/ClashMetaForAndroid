package com.github.kr328.clash

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.common.util.setUUID
import com.github.kr328.clash.common.util.ticker
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.bridge.Bridge
import com.github.kr328.clash.core.bridge.ClashException
import com.github.kr328.clash.core.model.ProxyGroup
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.MainDesign
import com.github.kr328.clash.design.ProfilesDesign
import com.github.kr328.clash.design.ProxyDesign
import com.github.kr328.clash.design.SettingsDesign
import com.github.kr328.clash.design.model.LogFile
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.util.AppUpdateFlow
import com.github.kr328.clash.util.AppUpdater
import com.github.kr328.clash.util.UpdateCheckResult
import com.github.kr328.clash.util.logsDir
import com.github.kr328.clash.util.startClashService
import com.github.kr328.clash.util.stopClashService
import com.github.kr328.clash.util.withClash
import com.github.kr328.clash.util.withProfile
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import com.github.kr328.clash.design.R as DesignR

/**
 * 应用主界面，在单个 Activity 内承载首页 / 代理 / 配置 / 设置 4 个常驻页签，
 * 并统一调度在线与离线代理交互、配置管理、服务启停及生命周期资源释放。
 */
class MainActivity : BaseActivity<MainDesign>() {
    override val usesFrostedTextBackdrop: Boolean = false

    // 嵌入主壳的 3 个子 Design 引用，便于在 onDestroy 时同步释放协程与 Insets 监听
    private var proxyDesignRef: ProxyDesign? = null
    private var profilesDesignRef: ProfilesDesign? = null
    private var settingsDesignRef: SettingsDesign? = null

    override fun onGlobalBackgroundUpdated() {
        design?.refreshBackgroundStyle(uiStore)
        proxyDesignRef?.refreshBackgroundStyle()
        profilesDesignRef?.refreshBackgroundStyle(uiStore)
        settingsDesignRef?.refreshBackgroundStyle(uiStore)
        settingsDesignRef?.refreshSummary(uiStore, uiStore.enableVpn)
    }

    // 首页当前模式记录，用于辅助首页节点卡片判断 Global / Direct 模式展示
    private var currentTunnelMode: TunnelState.Mode = TunnelState.Mode.Rule

    // 代理页运行时状态（统一在主协程内读写，配合 proxyGeneration 丢弃过期异步加载结果）
    private var proxyOnlineMode: Boolean = false
    private var proxyOverrideMode: TunnelState.Mode? = null
    private var proxyGroupNames: List<String> = emptyList()
    private var proxyStates: List<ProxyState> = emptyList()
    private var unorderedProxyStates: Map<String, ProxyState> = emptyMap()
    private val proxyReloadLock = Semaphore(10)
    private var proxyGeneration: Long = 0L
    private var proxyInitialized: Boolean = false
    private var proxyNeedsSync: Boolean = false

    // 配置页运行时状态
    private var profilesInitialized: Boolean = false
    private var updatingAllProfiles: Boolean = false

    // 应用自更新运行时状态
    private var checkingUpdate: Boolean = false
    private var retrySilentUpdateOnClashStart: Boolean = false
    private var restoredInitialTab: MainDesign.MainTab = MainDesign.MainTab.Home

    // 非首页页签时拦截系统返回并驱动跟手预见式返回动画；回到首页后自动交还系统预见式返回桌面动画
    private val tabBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            val mainDesign = design ?: return
            if (mainDesign.currentTab != MainDesign.MainTab.Home) {
                mainDesign.updateTabPredictiveBack(
                    progress = backEvent.progress,
                    fromLeftEdge = backEvent.swipeEdge == BackEventCompat.EDGE_LEFT
                )
            }
        }

        override fun handleOnBackCancelled() {
            design?.cancelTabPredictiveBack()
        }

        override fun handleOnBackPressed() {
            val mainDesign = design
            if (mainDesign != null && mainDesign.currentTab != MainDesign.MainTab.Home) {
                mainDesign.commitTabPredictiveBackToHome()
            } else {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    override suspend fun main() {
        val mainDesign = MainDesign(this)
        val proxyDesign = ProxyDesign(
            context = this,
            overrideMode = null,
            groupNames = emptyList(),
            uiStore = uiStore,
            embeddedInMain = true
        )
        val profilesDesign = ProfilesDesign(this, embeddedInMain = true)
        val settingsDesign = SettingsDesign(this, embeddedInMain = true)

        proxyDesignRef = proxyDesign
        profilesDesignRef = profilesDesign
        settingsDesignRef = settingsDesign

        // 托管代理页异步分组加载与测速任务，原地重建策略组时统一取消旧代次任务
        val proxyJobs = SupervisorJob(currentCoroutineContext()[Job])
        // 将同步的页签切换回调转为串行事件，在主 select 循环内按需刷新避免并发竞争
        val tabSelections = Channel<MainDesign.MainTab>(Channel.CONFLATED)

        try {
            mainDesign.onTabReselected = { tab ->
                when (tab) {
                    MainDesign.MainTab.Proxy -> proxyDesign.scrollToTop()
                    MainDesign.MainTab.Profiles -> profilesDesign.scrollToTop()
                    MainDesign.MainTab.Settings -> settingsDesign.scrollToTop()
                    MainDesign.MainTab.Home -> Unit
                }
            }
            mainDesign.onTabSelected = { tab ->
                tabBackCallback.isEnabled = tab != MainDesign.MainTab.Home
                tabSelections.trySend(tab)
            }

            mainDesign.attachTabViews(
                proxyRoot = proxyDesign.root,
                profilesRoot = profilesDesign.root,
                settingsRoot = settingsDesign.root
            )
            if (restoredInitialTab != MainDesign.MainTab.Home) {
                mainDesign.selectTab(restoredInitialTab, smoothScroll = false)
                tabBackCallback.isEnabled = true
            }
            setContentDesign(mainDesign)
            mainDesign.bindFloatingNavBlurBackdrop(globalBackdropView)

            // 首次进入主界面时初始化首页、设置版本号、配置列表与代理分组，确保切页即可直接展示
            mainDesign.fetch()
            refreshHomeNodeSummary(mainDesign)
            refreshHomeLogsSummary(mainDesign)
            settingsDesign.setAppVersion(queryAppShortVersionName())
            settingsDesign.refreshSummary(uiStore, uiStore.enableVpn)
            profilesDesign.fetch()
            profilesInitialized = true
            refreshProxyTab(
                proxyDesign = proxyDesign,
                proxyJobs = proxyJobs,
                forceRebind = true,
                reloadIfUnchanged = true
            )

            // 清理此前更新遗留的旧安装包缓存，并在满足条件时发起每日一次的静默更新检查
            launch(Dispatchers.IO) {
                AppUpdater.cleanupOldApks(this@MainActivity)
            }
            if (AppUpdater.shouldAutoCheck(uiStore)) {
                launch {
                    runUpdateCheck(
                        mainDesign = mainDesign,
                        settingsDesign = settingsDesign,
                        isManual = false
                    )
                }
            }

            // 冷启动首轮 Event.ActivityStart 与上述初始化紧邻，跳过一次重复全量拉取
            var skipFirstActivityStart = true

            val trafficTicker = ticker(TimeUnit.SECONDS.toMillis(1))
            val profileElapsedTicker = ticker(TimeUnit.MINUTES.toMillis(1))

            while (isActive) {
                select<Unit> {
                    events.onReceive { event ->
                        when (event) {
                            Event.ActivityStart -> {
                                if (skipFirstActivityStart) {
                                    skipFirstActivityStart = false
                                } else {
                                    mainDesign.fetch()
                                    refreshHomeNodeSummary(mainDesign)
                                    refreshHomeLogsSummary(mainDesign)
                                    settingsDesign.refreshSummary(uiStore, uiStore.enableVpn)
                                    profilesDesign.fetch()
                                    profilesInitialized = true

                                    if (mainDesign.currentTab == MainDesign.MainTab.Proxy) {
                                        refreshProxyTab(
                                            proxyDesign = proxyDesign,
                                            proxyJobs = proxyJobs,
                                            forceRebind = false,
                                            reloadIfUnchanged = true
                                        )
                                    } else {
                                        proxyNeedsSync = true
                                    }
                                }
                            }
                            Event.ActivityStop -> {
                                skipFirstActivityStart = false
                            }
                            Event.ServiceRecreated,
                            Event.ClashStart,
                            Event.ClashStop,
                            Event.ProfileLoaded,
                            Event.ProfileChanged -> {
                                mainDesign.fetch(preferOverrideMode = event == Event.ClashStart)

                                if (event == Event.ProfileChanged || event == Event.ServiceRecreated) {
                                    profilesDesign.fetch()
                                    profilesInitialized = true
                                }

                                // 启停切换或配置变更时原地重建代理分组视图，不重启 MainActivity
                                refreshProxyTab(
                                    proxyDesign = proxyDesign,
                                    proxyJobs = proxyJobs,
                                    forceRebind = true,
                                    reloadIfUnchanged = true
                                )
                                refreshHomeNodeSummary(mainDesign)

                                // 若冷启动时因未开代理导致静默检查失败，在本次开启 Clash 后补查一次
                                if (event == Event.ClashStart &&
                                    retrySilentUpdateOnClashStart &&
                                    AppUpdater.shouldAutoCheck(uiStore)
                                ) {
                                    retrySilentUpdateOnClashStart = false
                                    launch {
                                        runUpdateCheck(
                                            mainDesign = mainDesign,
                                            settingsDesign = settingsDesign,
                                            isManual = false
                                        )
                                    }
                                }
                            }
                            Event.ProfileUpdateCompleted -> {
                                mainDesign.fetch()
                                profilesDesign.fetch()
                                profilesInitialized = true
                                refreshHomeNodeSummary(mainDesign)
                            }
                            else -> Unit
                        }
                    }

                    tabSelections.onReceive { tab ->
                        when (tab) {
                            MainDesign.MainTab.Proxy -> {
                                // 仅在未初始化、回前台待同步或在线/离线状态变化时按需刷新，避免冗余重绘丢失滚动位置
                                if (!proxyInitialized || proxyNeedsSync || proxyOnlineMode != clashRunning) {
                                    refreshProxyTab(
                                        proxyDesign = proxyDesign,
                                        proxyJobs = proxyJobs,
                                        forceRebind = false,
                                        reloadIfUnchanged = true
                                    )
                                }
                            }
                            MainDesign.MainTab.Profiles -> {
                                profilesDesign.updateElapsed()
                                if (!profilesInitialized) {
                                    profilesDesign.fetch()
                                    profilesInitialized = true
                                }
                            }
                            MainDesign.MainTab.Home -> {
                                mainDesign.updateActiveProfileElapsed()
                                refreshHomeLogsSummary(mainDesign)
                            }
                            MainDesign.MainTab.Settings -> {
                                settingsDesign.refreshSummary(uiStore, uiStore.enableVpn)
                            }
                        }
                    }

                    mainDesign.requests.onReceive { request ->
                        handleMainRequest(mainDesign, proxyDesign, proxyJobs, request)
                    }

                    proxyDesign.requests.onReceive { request ->
                        handleProxyRequest(mainDesign, proxyDesign, proxyJobs, request)
                    }

                    profilesDesign.requests.onReceive { request ->
                        handleProfilesRequest(mainDesign, profilesDesign, request)
                    }

                    settingsDesign.requests.onReceive { request ->
                        handleSettingsRequest(mainDesign, settingsDesign, request)
                    }

                    if (clashRunning) {
                        trafficTicker.onReceive {
                            mainDesign.fetchTraffic()
                        }
                    }

                    if (activityStarted) {
                        profileElapsedTicker.onReceive {
                            profilesDesign.updateElapsed()
                            mainDesign.updateActiveProfileElapsed()
                        }
                    }
                }
            }
        } finally {
            // 退出主循环时释放异步任务、回调以及全部子 Design，确保注销 Insets 监听
            proxyJobs.cancel()
            tabSelections.close()
            mainDesign.onTabSelected = null
            mainDesign.onTabReselected = null
            proxyDesign.cancel()
            profilesDesign.cancel()
            settingsDesign.cancel()
            mainDesign.cancel()
            proxyDesignRef = null
            profilesDesignRef = null
            settingsDesignRef = null
        }
    }

    /**
     * 处理首页页签的所有交互请求；代理 / 配置 / 设置入口直接原地切换主壳页签。
     */
    private suspend fun handleMainRequest(
        mainDesign: MainDesign,
        proxyDesign: ProxyDesign,
        proxyJobs: Job,
        request: MainDesign.Request,
    ) {
        when (request) {
            MainDesign.Request.ToggleStatus -> {
                if (clashRunning) {
                    stopClashService()
                } else {
                    mainDesign.startClash()
                }
            }
            // 未启动服务时也不拦截，允许直接切入代理页离线查看节点与测速
            MainDesign.Request.OpenProxy ->
                mainDesign.selectTab(MainDesign.MainTab.Proxy, true)
            MainDesign.Request.OpenProfiles ->
                mainDesign.selectTab(MainDesign.MainTab.Profiles, true)
            MainDesign.Request.OpenSettings ->
                mainDesign.selectTab(MainDesign.MainTab.Settings, true)
            MainDesign.Request.OpenProviders ->
                startActivity(ProvidersActivity::class.intent)
            MainDesign.Request.OpenLogs -> {
                if (LogcatService.running) {
                    startActivity(LogcatActivity::class.intent)
                } else {
                    startActivity(LogsActivity::class.intent)
                }
            }
            MainDesign.Request.SwitchModeRule ->
                applyTunnelModeOverride(mainDesign, proxyDesign, proxyJobs, TunnelState.Mode.Rule, fromProxyMenu = false)
            MainDesign.Request.SwitchModeGlobal ->
                applyTunnelModeOverride(mainDesign, proxyDesign, proxyJobs, TunnelState.Mode.Global, fromProxyMenu = false)
            MainDesign.Request.SwitchModeDirect ->
                applyTunnelModeOverride(mainDesign, proxyDesign, proxyJobs, TunnelState.Mode.Direct, fromProxyMenu = false)
        }
    }

    /**
     * 处理代理页签的所有交互请求，支持在线与离线模式无缝衔接且离线绝不修改服务启动状态。
     */
    private suspend fun handleProxyRequest(
        mainDesign: MainDesign,
        proxyDesign: ProxyDesign,
        proxyJobs: Job,
        request: ProxyDesign.Request,
    ) {
        when (request) {
            ProxyDesign.Request.ReLaunch -> {
                // 切换“隐藏不可选组”等筛选条件时原地重建分组，不重启 MainActivity
                refreshProxyTab(
                    proxyDesign = proxyDesign,
                    proxyJobs = proxyJobs,
                    forceRebind = true,
                    reloadIfUnchanged = true
                )
            }
            ProxyDesign.Request.ReloadAll -> {
                reloadAllProxyGroups(proxyDesign, proxyJobs)
            }
            is ProxyDesign.Request.Reload -> {
                val generation = proxyGeneration
                launch(proxyJobs) {
                    reloadProxyGroup(
                        proxyDesign = proxyDesign,
                        index = request.index,
                        expectedGeneration = generation
                    )
                }
            }
            is ProxyDesign.Request.Select -> {
                val generation = proxyGeneration
                val groupName = proxyGroupNames.getOrNull(request.index) ?: return
                val state = proxyStates.getOrNull(request.index) ?: return
                val online = proxyOnlineMode

                try {
                    val patched = withClash {
                        if (online) {
                            patchSelector(groupName, request.name)
                        } else {
                            patchOfflineSelector(groupName, request.name)
                        }
                    }

                    if (generation == proxyGeneration && (online || patched)) {
                        state.now = request.name
                        proxyDesign.requestRedrawVisible()
                        refreshHomeNodeSummary(mainDesign)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("Patch proxy selector failed: $groupName -> ${request.name} (online=$online)", e)
                    mainDesign.showToast(
                        e.message ?: getString(DesignR.string.error),
                        ToastDuration.Short
                    ) {
                        setAnchorView(mainDesign.toastAnchorView)
                    }
                }
            }
            is ProxyDesign.Request.UrlTest -> {
                val generation = proxyGeneration
                val groupName = proxyGroupNames.getOrNull(request.index) ?: return
                val online = proxyOnlineMode

                launch(proxyJobs) {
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
                            reloadSucceeded = reloadProxyGroup(
                                proxyDesign = proxyDesign,
                                index = request.index,
                                expectedGeneration = generation
                            )
                            if (reloadSucceeded) {
                                refreshHomeNodeSummary(mainDesign)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("Proxy url test failed: $groupName (online=$online)", e)
                        if (generation == proxyGeneration && isActive) {
                            mainDesign.showToast(
                                e.message ?: getString(DesignR.string.error),
                                ToastDuration.Short
                            ) {
                                setAnchorView(mainDesign.toastAnchorView)
                            }
                        }
                    } finally {
                        // 测速或刷新异常未能走到 updateGroup 时主动复位顶部测速按钮，避免卡死在加载态
                        if (!reloadSucceeded && generation == proxyGeneration && !isDestroyed) {
                            withContext(NonCancellable) {
                                proxyDesign.finishUrlTesting(request.index)
                            }
                        }
                    }
                }
            }
            is ProxyDesign.Request.PatchMode -> {
                applyTunnelModeOverride(
                    mainDesign = mainDesign,
                    proxyDesign = proxyDesign,
                    proxyJobs = proxyJobs,
                    targetMode = request.mode,
                    fromProxyMenu = true
                )
            }
        }
    }

    /**
     * 完整承接原 ProfilesActivity 的配置增删改、切换、批量更新与二维码分享能力。
     */
    private suspend fun handleProfilesRequest(
        mainDesign: MainDesign,
        profilesDesign: ProfilesDesign,
        request: ProfilesDesign.Request,
    ) {
        when (request) {
            ProfilesDesign.Request.Create ->
                startActivity(NewProfileActivity::class.intent)
            ProfilesDesign.Request.UpdateAll -> {
                if (updatingAllProfiles) return
                updatingAllProfiles = true

                launch {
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
                            mainDesign.showToast(
                                e.message ?: getString(DesignR.string.error),
                                ToastDuration.Long
                            ) {
                                setAnchorView(mainDesign.toastAnchorView)
                            }
                        }
                    } finally {
                        withContext(NonCancellable + Dispatchers.Main) {
                            updatingAllProfiles = false
                            if (!isDestroyed) {
                                profilesDesign.finishUpdateAll()
                            }
                        }
                    }
                }
            }
            is ProfilesDesign.Request.Update ->
                withProfile { update(request.profile.uuid) }
            is ProfilesDesign.Request.Delete ->
                withProfile { delete(request.profile.uuid) }
            is ProfilesDesign.Request.Edit ->
                startActivity(PropertiesActivity::class.intent.setUUID(request.profile.uuid))
            is ProfilesDesign.Request.Active -> {
                if (request.profile.imported) {
                    withProfile {
                        setActive(request.profile)
                    }
                } else {
                    // 通过外层主壳 CoordinatorLayout 弹出未保存提示，确保 Snackbar 锚定在悬浮导航栏上方
                    mainDesign.showToast(DesignR.string.active_unsaved_tips, ToastDuration.Long) {
                        setAnchorView(mainDesign.toastAnchorView)
                        setAction(DesignR.string.edit) {
                            startActivity(PropertiesActivity::class.intent.setUUID(request.profile.uuid))
                        }
                    }
                }
            }
            is ProfilesDesign.Request.Duplicate -> {
                try {
                    val uuid = withProfile { clone(request.profile.uuid) }
                    startActivity(PropertiesActivity::class.intent.setUUID(uuid))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("Clone profile failed: ${request.profile.uuid}", e)
                    mainDesign.showToast(
                        e.message ?: getString(DesignR.string.error),
                        ToastDuration.Long
                    ) {
                        setAnchorView(mainDesign.toastAnchorView)
                    }
                }
            }
            is ProfilesDesign.Request.ShareQrCode -> {
                // 对话框展示期间会挂起至关闭，放到独立协程中避免阻塞主 select 循环
                launch {
                    profilesDesign.showProfileQrCode(request.profile)
                }
            }
        }
    }

    /**
     * 完整承接原 SettingsActivity 的二级设置页面跳转以及检查更新、帮助与关于入口。
     */
    private suspend fun handleSettingsRequest(
        mainDesign: MainDesign,
        settingsDesign: SettingsDesign,
        request: SettingsDesign.Request,
    ) {
        when (request) {
            SettingsDesign.Request.StartBackground ->
                startActivity(BackgroundSettingsActivity::class.intent)
            SettingsDesign.Request.StartApp ->
                startActivity(AppSettingsActivity::class.intent)
            SettingsDesign.Request.StartNetwork ->
                startActivity(NetworkSettingsActivity::class.intent)
            SettingsDesign.Request.StartOverride ->
                startActivity(OverrideSettingsActivity::class.intent)
            SettingsDesign.Request.StartMetaFeature ->
                startActivity(MetaFeatureSettingsActivity::class.intent)
            SettingsDesign.Request.StartHelp ->
                startActivity(HelpActivity::class.intent)
            SettingsDesign.Request.CheckUpdate -> {
                // 检查更新与下载对话框会挂起等待网络和用户操作，放到独立协程避免阻塞主 select 循环
                launch {
                    runUpdateCheck(
                        mainDesign = mainDesign,
                        settingsDesign = settingsDesign,
                        isManual = true
                    )
                }
            }
            SettingsDesign.Request.StartAbout ->
                settingsDesign.showAbout(queryAppVersionName())
        }
    }

    /**
     * 执行应用更新检查；支持启动时静默检查（失败不打扰）与设置页手动检查（给出完整反馈）。
     */
    private suspend fun runUpdateCheck(
        mainDesign: MainDesign,
        settingsDesign: SettingsDesign,
        isManual: Boolean,
    ) {
        if (checkingUpdate) {
            if (isManual) {
                mainDesign.showToast(DesignR.string.check_update_checking, ToastDuration.Short) {
                    setAnchorView(mainDesign.toastAnchorView)
                }
            }
            return
        }

        checkingUpdate = true
        try {
            if (isManual) {
                settingsDesign.setUpdateSummary(getString(DesignR.string.check_update_checking))
            }

            val result = AppUpdater.checkForUpdate()
            uiStore.lastUpdateCheckTime = System.currentTimeMillis()
            retrySilentUpdateOnClashStart = false

            when (result) {
                is UpdateCheckResult.NewVersion -> {
                    settingsDesign.setUpdateSummary(
                        getString(DesignR.string.check_update_new_version_subtext, result.info.versionName)
                    )

                    val shouldPrompt = isManual || uiStore.ignoredUpdateVersionCode != result.info.versionCode
                    if (shouldPrompt) {
                        AppUpdateFlow.promptAndInstallUpdate(
                            activity = this,
                            uiStore = uiStore,
                            info = result.info,
                        ) { message ->
                            mainDesign.showToast(message, ToastDuration.Long) {
                                setAnchorView(mainDesign.toastAnchorView)
                            }
                        }
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    settingsDesign.setUpdateSummary(getString(DesignR.string.check_update_up_to_date))
                    if (isManual) {
                        mainDesign.showToast(DesignR.string.check_update_up_to_date, ToastDuration.Short) {
                            setAnchorView(mainDesign.toastAnchorView)
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Check app update failed (manual=$isManual)", e)
            if (isManual) {
                settingsDesign.setUpdateSummary(getString(DesignR.string.check_update_summary_idle))
                mainDesign.showToast(DesignR.string.check_update_failed, ToastDuration.Long) {
                    setAnchorView(mainDesign.toastAnchorView)
                }
            } else if (!clashRunning) {
                retrySilentUpdateOnClashStart = true
            }
        } finally {
            checkingUpdate = false
        }
    }

    /**
     * 按当前服务运行状态刷新代理页签的在线/离线模式、覆写模式与策略组。
     *
     * @param forceRebind 为 true 时原地重建策略组视图并重新加载全部分组；
     *                    为 false 时仅在在线/离线状态或分组列表变化时重建，未变化则保留滚动位置。
     * @param reloadIfUnchanged 未触发重建时，是否原地重新拉取各分组节点与延迟。
     */
    private suspend fun refreshProxyTab(
        proxyDesign: ProxyDesign,
        proxyJobs: Job,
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
        proxyDesign.setOfflineMode(!online)

        val needRebind = forceRebind ||
            !proxyInitialized ||
            online != proxyOnlineMode ||
            newGroupNames != proxyGroupNames

        if (needRebind) {
            proxyGeneration += 1
            proxyJobs.cancelChildren()

            proxyOnlineMode = online
            proxyOverrideMode = newOverrideMode
            proxyGroupNames = newGroupNames
            proxyStates = List(newGroupNames.size) { ProxyState("?") }
            unorderedProxyStates = newGroupNames.indices.associate { index ->
                newGroupNames[index] to proxyStates[index]
            }
            proxyInitialized = true

            proxyDesign.rebindGroups(newOverrideMode, newGroupNames)
            reloadAllProxyGroups(proxyDesign, proxyJobs)
            return
        }

        if (proxyOverrideMode != newOverrideMode) {
            proxyOverrideMode = newOverrideMode
            proxyDesign.updateOverrideMode(newOverrideMode)
        }

        if (reloadIfUnchanged) {
            reloadAllProxyGroups(proxyDesign, proxyJobs)
        }
    }

    /**
     * 触发当前所有代理分组的并发刷新，并携带当前代次以防与后续原地重建冲突。
     */
    private fun reloadAllProxyGroups(proxyDesign: ProxyDesign, proxyJobs: Job) {
        val generation = proxyGeneration
        for (index in proxyGroupNames.indices) {
            launch(proxyJobs) {
                reloadProxyGroup(
                    proxyDesign = proxyDesign,
                    index = index,
                    expectedGeneration = generation
                )
            }
        }
    }

    /**
     * 加载单个代理分组的节点列表与选中状态；成功更新 UI 返回 true，跳过或异常返回 false。
     */
    private suspend fun reloadProxyGroup(
        proxyDesign: ProxyDesign,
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

        proxyDesign.updateGroup(
            position = index,
            proxies = group.proxies,
            selectable = group.type == "Selector",
            parent = state,
            links = links
        )

        return true
    }

    /**
     * 强制刷新 ProxyDesign 右上角弹出菜单的模式勾选态。
     * 因为 ProxyMenu 点击菜单项时会先翻转本地 isChecked，且 updateOverrideMode 在同值时会提前返回，
     * 这里先切到临时值再切回目标值，确保缓存的 PopupMenu 被重建并与真实模式一致。
     */
    private fun resetProxyOverrideMenu(proxyDesign: ProxyDesign, mode: TunnelState.Mode?) {
        val temporaryMode = if (mode == TunnelState.Mode.Rule) {
            TunnelState.Mode.Global
        } else {
            TunnelState.Mode.Rule
        }
        proxyDesign.updateOverrideMode(temporaryMode)
        proxyDesign.updateOverrideMode(mode)
    }

    private suspend fun MainDesign.fetch(preferOverrideMode: Boolean = false) {
        setClashRunning(clashRunning)

        val state = withClash {
            queryTunnelState()
        }
        val providers = withClash {
            queryProviders()
        }

        // 启动瞬间的 ClashStart 广播可能早于配置加载完成，优先使用覆写模式避免界面短暂回闪
        val resolvedMode = if (preferOverrideMode) {
            queryEffectiveOverrideMode() ?: state.mode
        } else {
            state.mode
        }

        currentTunnelMode = resolvedMode
        setMode(resolvedMode)
        setProviderCount(providers.size)

        withProfile {
            setActiveProfile(queryActive())
        }
    }

    /**
     * 刷新首页通栏“日志”卡片的录制状态与本地日志文件数量。
     */
    private suspend fun refreshHomeLogsSummary(mainDesign: MainDesign) {
        try {
            val savedCount = withContext(Dispatchers.IO) {
                logsDir.listFiles()?.count { LogFile.parseFromFileName(it.name) != null } ?: 0
            }
            mainDesign.setLogsSummary(
                MainDesign.LogsSummary(
                    isRecording = LogcatService.running,
                    savedCount = savedCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Refresh home logs summary failed", e)
        }
    }

    /**
     * 解析并刷新首页通栏“当前节点”卡片。
     * 规则：Global 模式优先取 GLOBAL，其余模式取首个 Selector 组（无 Selector 时回退首个分组），
     * 并自动追踪嵌套子组直到最终真实落地节点（带防环保护）。
     */
    private suspend fun refreshHomeNodeSummary(mainDesign: MainDesign) {
        val online = clashRunning
        if (currentTunnelMode == TunnelState.Mode.Direct) {
            mainDesign.setCurrentNodeSummary(
                MainDesign.CurrentNodeSummary(
                    isOffline = !online,
                    isDirectMode = true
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
                mainDesign.setCurrentNodeSummary(
                    MainDesign.CurrentNodeSummary(isOffline = !online)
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

            // 1. 选定主力策略组：Global 模式优先 GLOBAL，否则取首个可选 Selector 组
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
            val primaryGroupName: String = resolvedPrimaryGroup ?: allGroupNames.first()

            // 2. 从主力组沿 now 向下追踪嵌套子组，直至找到最终真实代理节点
            val groupNameSet = allGroupNames.toHashSet()
            val visited = HashSet<String>()
            var traceGroupName: String = primaryGroupName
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

            mainDesign.setCurrentNodeSummary(
                MainDesign.CurrentNodeSummary(
                    nodeName = resolvedNodeName,
                    groupName = primaryGroupName,
                    protocolType = resolvedProtocol,
                    delayMs = resolvedDelay,
                    isOffline = !online,
                    isDirectMode = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Refresh home node summary failed (online=$online)", e)
        }
    }

    private suspend fun ProfilesDesign.fetch() {
        withProfile {
            patchProfiles(queryAll())
        }
    }

    private suspend fun MainDesign.fetchTraffic() {
        withClash {
            setForwarded(queryTrafficTotal())
        }
    }

    /**
     * 查询当前生效的模式覆写；兼容旧会话覆写，优先返回 Session，其次返回 Persist。
     */
    private suspend fun queryEffectiveOverrideMode(): TunnelState.Mode? {
        return withClash {
            queryOverride(Clash.OverrideSlot.Session).mode
                ?: queryOverride(Clash.OverrideSlot.Persist).mode
        }
    }

    /**
     * 统一处理首页快捷模式切换与代理页右上角模式菜单选择；
     * 通过 Persist 覆写持久化模式，使服务未启动时也能预选模式并在启动后自动生效。
     */
    private suspend fun applyTunnelModeOverride(
        mainDesign: MainDesign,
        proxyDesign: ProxyDesign,
        proxyJobs: Job,
        targetMode: TunnelState.Mode?,
        fromProxyMenu: Boolean,
    ) {
        val online = clashRunning

        // 重复点击当前已生效的相同模式时直接返回，避免在线状态下触发无意义的配置重载
        if (fromProxyMenu && proxyOverrideMode == targetMode) {
            resetProxyOverrideMenu(proxyDesign, proxyOverrideMode)
            return
        }
        if (!fromProxyMenu && targetMode != null && currentTunnelMode == targetMode) {
            if (proxyOverrideMode == targetMode || (online && proxyOverrideMode == null)) {
                return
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
            if (fromProxyMenu) {
                resetProxyOverrideMenu(proxyDesign, targetMode)
            } else {
                proxyDesign.updateOverrideMode(targetMode)
            }

            currentTunnelMode = resolvedMode
            mainDesign.setMode(resolvedMode)

            if (online) {
                // 在线时 patchOverride 会触发 ConfigurationModule 异步重载并发出 ProfileLoaded
                refreshHomeNodeSummary(mainDesign)
            } else {
                // 离线时不会收到 ProfileLoaded 广播，主动原地刷新代理分组（如 GLOBAL 增删）与首页节点卡片
                refreshProxyTab(
                    proxyDesign = proxyDesign,
                    proxyJobs = proxyJobs,
                    forceRebind = false,
                    reloadIfUnchanged = false
                )
                refreshHomeNodeSummary(mainDesign)
            }

            val tipMessage = formatModeSwitchToast(targetMode, online)
            mainDesign.showToast(tipMessage, ToastDuration.Short) {
                setAnchorView(mainDesign.toastAnchorView)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Apply tunnel mode override failed: $targetMode (online=$online)", e)
            if (fromProxyMenu) {
                resetProxyOverrideMenu(proxyDesign, proxyOverrideMode)
            }
            mainDesign.showToast(
                e.message ?: getString(DesignR.string.error),
                ToastDuration.Short
            ) {
                setAnchorView(mainDesign.toastAnchorView)
            }
        }
    }

    /**
     * 按在线/离线状态生成模式切换提示文案，避免给出与持久化行为矛盾的会话提示。
     */
    private fun formatModeSwitchToast(targetMode: TunnelState.Mode?, online: Boolean): String {
        if (targetMode == null) {
            return getString(DesignR.string.mode_follow_profile_tips)
        }

        val modeLabel = when (targetMode) {
            TunnelState.Mode.Direct -> getString(DesignR.string.direct_mode)
            TunnelState.Mode.Global -> getString(DesignR.string.global_mode)
            else -> getString(DesignR.string.rule_mode)
        }

        return if (online) {
            getString(DesignR.string.format_mode_switched, modeLabel)
        } else {
            getString(DesignR.string.format_mode_preselected, modeLabel)
        }
    }

    private suspend fun MainDesign.startClash() {
        val active = withProfile { queryActive() }

        if (active == null || !active.imported) {
            showToast(DesignR.string.no_profile_selected, ToastDuration.Long) {
                setAnchorView(toastAnchorView)
                setAction(DesignR.string.profiles) {
                    selectTab(MainDesign.MainTab.Profiles, true)
                }
            }

            return
        }

        val vpnRequest = startClashService()

        try {
            if (vpnRequest != null) {
                val result = startActivityForResult(
                    ActivityResultContracts.StartActivityForResult(),
                    vpnRequest
                )

                if (result.resultCode == RESULT_OK) {
                    startClashService()
                }
            }
        } catch (e: Exception) {
            showToast(DesignR.string.unable_to_start_vpn, ToastDuration.Long) {
                setAnchorView(toastAnchorView)
            }
        }
    }

    private suspend fun queryAppShortVersionName(): String {
        return withContext(Dispatchers.IO) {
            packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        }
    }

    private suspend fun queryAppVersionName(): String {
        return withContext(Dispatchers.IO) {
            packageManager.getPackageInfo(packageName, 0).versionName + "\n" + Bridge.nativeCoreVersion().replace("_", "-")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedTabOrdinal = savedInstanceState?.getInt(KEY_CURRENT_TAB, 0) ?: 0
        restoredInitialTab = MainDesign.MainTab.values().getOrElse(savedTabOrdinal) { MainDesign.MainTab.Home }
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, tabBackCallback)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val requestPermissionLauncher =
                registerForActivityResult(RequestPermission()) { _ ->
                }
            if (ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setupShortcuts()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val tabOrdinal = design?.currentTab?.ordinal ?: restoredInitialTab.ordinal
        outState.putInt(KEY_CURRENT_TAB, tabOrdinal)
    }

    override fun onDestroy() {
        // Activity 销毁时立即同步取消嵌入的子 Design，确保窗口卸载前注销 Insets 监听
        proxyDesignRef?.cancel()
        profilesDesignRef?.cancel()
        settingsDesignRef?.cancel()
        proxyDesignRef = null
        profilesDesignRef = null
        settingsDesignRef = null
        super.onDestroy()
    }

    override fun onStopped(cause: String?) {
        events.trySend(Event.ClashStop)

        if (cause != null && activityStarted) {
            launch {
                val mainDesign = design ?: return@launch
                val message = ClashException(cause).message ?: "Unknown"
                mainDesign.showToast(message, ToastDuration.Long) {
                    setAnchorView(mainDesign.toastAnchorView)
                    setAction(DesignR.string.detail) {
                        MaterialAlertDialogBuilder(it.context)
                            .setTitle(DesignR.string.error)
                            .setMessage(message)
                            .setCancelable(true)
                            .setPositiveButton(DesignR.string.ok) { _, _ -> }
                            .show()
                    }
                }
            }
        }
    }

    override fun onProfileUpdateCompleted(uuid: UUID?) {
        super.onProfileUpdateCompleted(uuid)
        if (uuid == null) return

        launch {
            val name = try {
                withProfile { queryByUUID(uuid)?.name }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Query updated profile failed: $uuid", e)
                null
            }
            val mainDesign = design ?: return@launch
            mainDesign.showToast(
                getString(DesignR.string.toast_profile_updated_complete, name.orEmpty()),
                ToastDuration.Long
            ) {
                setAnchorView(mainDesign.toastAnchorView)
            }
        }
    }

    override fun onProfileUpdateFailed(uuid: UUID?, reason: String?) {
        super.onProfileUpdateFailed(uuid, reason)
        if (uuid == null) return

        launch {
            val name = try {
                withProfile { queryByUUID(uuid)?.name }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Query failed profile failed: $uuid", e)
                null
            }
            val mainDesign = design ?: return@launch
            mainDesign.showToast(
                getString(DesignR.string.toast_profile_updated_failed, name.orEmpty(), reason.orEmpty()),
                ToastDuration.Long
            ) {
                setAnchorView(mainDesign.toastAnchorView)
                setAction(DesignR.string.edit) {
                    startActivity(PropertiesActivity::class.intent.setUUID(uuid))
                }
            }
        }
    }

    private fun setupShortcuts() {
        // 隐藏桌面图标时跳过动态快捷方式注册
        if (uiStore.hideAppIcon) return

        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
            Intent.FLAG_ACTIVITY_NO_ANIMATION

        val toggle = ShortcutInfoCompat.Builder(this, "toggle_clash")
            .setShortLabel(getString(DesignR.string.shortcut_toggle_short))
            .setLongLabel(getString(DesignR.string.shortcut_toggle_long))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_all))
            .setIntent(
                Intent(Intents.ACTION_TOGGLE_CLASH)
                    .setClassName(this, ExternalControlActivity::class.java.name)
                    .addFlags(flags)
            )
            .setRank(0)
            .build()

        val start = ShortcutInfoCompat.Builder(this, "start_clash")
            .setShortLabel(getString(DesignR.string.shortcut_start_short))
            .setLongLabel(getString(DesignR.string.shortcut_start_long))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_on))
            .setIntent(
                Intent(Intents.ACTION_START_CLASH)
                    .setClassName(this, ExternalControlActivity::class.java.name)
                    .addFlags(flags)
            )
            .setRank(1)
            .build()

        val stop = ShortcutInfoCompat.Builder(this, "stop_clash")
            .setShortLabel(getString(DesignR.string.shortcut_stop_short))
            .setLongLabel(getString(DesignR.string.shortcut_stop_long))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_off))
            .setIntent(
                Intent(Intents.ACTION_STOP_CLASH)
                    .setClassName(this, ExternalControlActivity::class.java.name)
                    .addFlags(flags)
            )
            .setRank(2)
            .build()

        ShortcutManagerCompat.setDynamicShortcuts(this, listOf(toggle, start, stop))
    }

    companion object {
        private const val KEY_CURRENT_TAB = "main_current_tab"
    }
}
