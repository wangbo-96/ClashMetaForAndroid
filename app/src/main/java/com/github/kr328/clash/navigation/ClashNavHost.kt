package com.github.kr328.clash.navigation

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.github.kr328.clash.LogcatService
import com.github.kr328.clash.RestartReceiver
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.util.componentName
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidToastHostState
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.LiquidWallpaperLayer
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.screen.accesscontrol.AccessControlScreen
import com.github.kr328.clash.design.compose.screen.background.BackgroundSettingsScreen
import com.github.kr328.clash.design.compose.screen.crash.AppCrashedScreen
import com.github.kr328.clash.design.compose.screen.files.FilesScreen
import com.github.kr328.clash.design.compose.screen.logs.LogcatScreen
import com.github.kr328.clash.design.compose.screen.logs.LogsScreen
import com.github.kr328.clash.design.compose.screen.main.MainHomeRequest
import com.github.kr328.clash.design.compose.screen.main.MainShellScreen
import com.github.kr328.clash.design.compose.screen.main.MainTab
import com.github.kr328.clash.design.compose.screen.newprofile.NewProfileScreen
import com.github.kr328.clash.design.compose.screen.preference.ApkBrokenScreen
import com.github.kr328.clash.design.compose.screen.preference.AppSettingsScreen
import com.github.kr328.clash.design.compose.screen.preference.HelpScreen
import com.github.kr328.clash.design.compose.screen.preference.MetaFeatureGeoImportType
import com.github.kr328.clash.design.compose.screen.preference.MetaFeatureSettingsScreen
import com.github.kr328.clash.design.compose.screen.preference.NetworkSettingsScreen
import com.github.kr328.clash.design.compose.screen.preference.OverrideSettingsScreen
import com.github.kr328.clash.design.compose.screen.preference.buildApkBrokenPreferenceState
import com.github.kr328.clash.design.compose.screen.preference.buildAppSettingsPreferenceController
import com.github.kr328.clash.design.compose.screen.preference.buildHelpPreferenceState
import com.github.kr328.clash.design.compose.screen.preference.buildMetaFeatureSettingsPreferenceController
import com.github.kr328.clash.design.compose.screen.preference.buildNetworkSettingsPreferenceController
import com.github.kr328.clash.design.compose.screen.preference.buildOverrideSettingsPreferenceState
import com.github.kr328.clash.design.compose.screen.profiles.ProfilesScreen
import com.github.kr328.clash.design.compose.screen.profiles.ProfilesScreenActions
import com.github.kr328.clash.design.compose.screen.properties.PropertiesScreen
import com.github.kr328.clash.design.compose.screen.providers.ProvidersScreen
import com.github.kr328.clash.design.compose.screen.proxy.ProxyScreen
import com.github.kr328.clash.design.compose.screen.proxy.ProxyScreenActions
import com.github.kr328.clash.design.compose.screen.settings.SettingsRequest
import com.github.kr328.clash.design.compose.screen.settings.SettingsScreen
import com.github.kr328.clash.design.compose.screen.unlock.UnlockTestScreen
import com.github.kr328.clash.design.compose.screen.unlock.UnlockTestScreenActions
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.model.Behavior
import com.github.kr328.clash.design.model.File
import com.github.kr328.clash.design.model.ProfileProvider
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.store.UiStore.Companion.mainActivityAlias
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.ui.logs.AppCrashedViewModel
import com.github.kr328.clash.ui.unlock.UnlockTestViewModel
import com.github.kr328.clash.ui.logs.LogcatViewModel
import com.github.kr328.clash.ui.logs.LogsViewModel
import com.github.kr328.clash.ui.main.MainTabViewModel
import com.github.kr328.clash.ui.network.ConnectionsRoute
import com.github.kr328.clash.ui.network.DnsQueryRoute
import com.github.kr328.clash.ui.network.RulesRoute
import com.github.kr328.clash.ui.profile.FilesViewModel
import com.github.kr328.clash.ui.profile.NewProfileViewModel
import com.github.kr328.clash.ui.profile.PropertiesViewModel
import com.github.kr328.clash.ui.profile.ProvidersViewModel
import com.github.kr328.clash.ui.profile.parseProfileImportLink
import com.github.kr328.clash.ui.settings.AccessControlViewModel
import com.github.kr328.clash.ui.settings.BackgroundSettingsViewModel
import com.github.kr328.clash.ui.settings.MetaFeatureSettingsViewModel
import com.github.kr328.clash.ui.settings.OverrideSettingsViewModel
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

/**
 * 全应用单 Activity 类型安全导航图（承载 4 页签主壳与全部 [AppRoute] 二级路由）：
 * 共享单一静止壁纸层与单一 Layer 3 模态/Toast 宿主，使用 Compose `rememberLauncherForActivityResult`
 * 与 `PredictiveBackHandler` 统一承接全部系统交互与返回动效。
 */
@Composable
fun ClashNavHost(
    navController: NavHostController,
    startDestination: AppRoute,
    activity: ComponentActivity,
    uiStore: UiStore,
    toastHostState: LiquidToastHostState,
    onHideFromRecentsChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    fun enqueueToast(
        message: String,
        duration: ToastDuration = ToastDuration.Short,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        toastHostState.enqueue(
            message = message,
            duration = duration,
            actionLabel = actionLabel,
            onAction = onAction,
        )
    }

    fun navigateUpOrFinish() {
        if (!navController.popBackStack()) {
            activity.finish()
        }
    }

    // 全屏覆盖式转场：打开时新页从左往右（-it -> 0）完整覆盖旧页，返回时顶页从右往左（0 -> -it）滑出露出下层页
    val pageSlideEasing = remember { CubicBezierEasing(0.28f, 0.0f, 0.18f, 1.0f) }
    val pageSlideDurationMs = 460

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            slideInHorizontally(tween(durationMillis = pageSlideDurationMs, easing = pageSlideEasing)) { -it }
        },
        exitTransition = {
            // 下层旧页原地保持完整时长，等顶层新页完全覆盖后再卸载，避免提前消失露底
            slideOutHorizontally(tween(durationMillis = pageSlideDurationMs, easing = pageSlideEasing)) { 0 }
        },
        popEnterTransition = {
            // 返回时下层旧页原地静止，随顶页向左滑出自然显露
            slideInHorizontally(tween(durationMillis = pageSlideDurationMs, easing = pageSlideEasing)) { 0 }
        },
        popExitTransition = {
            slideOutHorizontally(tween(durationMillis = pageSlideDurationMs, easing = pageSlideEasing)) { -it }
        },
        modifier = modifier.fillMaxSize(),
    ) {
        // ==================== 1. Main（4 页签常驻主壳：首页 / 代理 / 配置 / 设置） ====================
        composable<AppRoute.Main> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.Main>()
            val vm: MainTabViewModel = viewModel(backStackEntry)

            var pendingVpnDeferred by remember { mutableStateOf<CompletableDeferred<Int>?>(null) }
            val vpnPrepareLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                pendingVpnDeferred?.complete(result.resultCode)
                pendingVpnDeferred = null
            }

            var pendingUnknownSourcesDeferred by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
            val unknownSourcesLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { _ ->
                pendingUnknownSourcesDeferred?.complete(Unit)
                pendingUnknownSourcesDeferred = null
            }

            // 承接配置页「+」悬浮菜单中的二维码扫码与外部提供方导入回调
            var lastProfileQrLaunchAtMs by remember { mutableStateOf(0L) }
            val profileScanLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
                when (result) {
                    is QRResult.QRSuccess -> {
                        val raw = result.content.rawValue
                            ?: result.content.rawBytes?.let { String(it) }.orEmpty()
                        val parsed = parseProfileImportLink(raw)
                        if (parsed == null) {
                            enqueueToast(
                                activity.getString(DesignR.string.invalid_url),
                                ToastDuration.Long,
                            )
                        } else {
                            vm.onCreateQrOrClipboardProfile(
                                url = parsed.url,
                                name = parsed.name,
                                onCreated = { uuid ->
                                    navController.navigate(
                                        AppRoute.Properties(uuid.toString(), fromCreate = true)
                                    )
                                },
                                showToast = ::enqueueToast,
                            )
                        }
                    }
                    QRResult.QRUserCanceled -> Unit
                    QRResult.QRMissingPermission -> {
                        toastHostState.showExceptionToast(
                            activity,
                            scope,
                            activity.getString(DesignR.string.import_from_qr_no_permission),
                        )
                    }
                    is QRResult.QRError -> {
                        toastHostState.showExceptionToast(
                            activity,
                            scope,
                            activity.getString(DesignR.string.import_from_qr_exception),
                        )
                    }
                }
            }

            val profileExternalProviderLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
                val uri = result.data?.data ?: return@rememberLauncherForActivityResult
                val initialName = result.data?.getStringExtra(Intents.EXTRA_NAME)
                vm.onCreateExternalProfile(
                    uri = uri,
                    initialName = initialName,
                    onCreated = { uuid ->
                        navController.navigate(
                            AppRoute.Properties(uuid.toString(), fromCreate = true)
                        )
                    },
                    showToast = ::enqueueToast,
                )
            }

            suspend fun launchVpnPrepare(intent: Intent): Int {
                val deferred = CompletableDeferred<Int>()
                pendingVpnDeferred?.cancel()
                pendingVpnDeferred = deferred
                return try {
                    vpnPrepareLauncher.launch(intent)
                    deferred.await()
                } finally {
                    if (pendingVpnDeferred === deferred) {
                        pendingVpnDeferred = null
                    }
                }
            }

            suspend fun launchUnknownSources(intent: Intent) {
                val deferred = CompletableDeferred<Unit>()
                pendingUnknownSourcesDeferred?.cancel()
                pendingUnknownSourcesDeferred = deferred
                try {
                    unknownSourcesLauncher.launch(intent)
                    deferred.await()
                } finally {
                    if (pendingUnknownSourcesDeferred === deferred) {
                        pendingUnknownSourcesDeferred = null
                    }
                }
            }

            LaunchedEffect(route.initialTab) {
                val targetTab = MainTab.entries.getOrNull(route.initialTab) ?: MainTab.Home
                if (targetTab != MainTab.Home) {
                    vm.selectTab(targetTab, smoothScroll = false)
                }
            }

            LaunchedEffect(Unit) {
                ClashRuntimeBus.events.collect { event ->
                    if (event == ClashRuntimeEvent.ClashStart) {
                        vm.maybeRetrySilentUpdate(
                            activity = activity,
                            launchUnknownSourcesSettings = ::launchUnknownSources,
                            showToast = ::enqueueToast,
                        )
                    }
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                vm.onHostStarted(
                    activity = activity,
                    launchUnknownSourcesSettings = ::launchUnknownSources,
                    showToast = ::enqueueToast,
                )
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                vm.onHostStopped()
            }

            // 非首页页签时启用系统预见式返回，跟手缩放平移并回到首页；有模态弹窗打开时交由弹窗层处理返回键，避免底层误触发动画
            val hasActiveModal = LocalLiquidModalHostState.current.currentModal != null
            PredictiveBackHandler(enabled = vm.mainState.currentTab != MainTab.Home && !hasActiveModal) { progressFlow ->
                try {
                    progressFlow.collect { backEvent ->
                        vm.updateTabPredictiveBack(
                            progress = backEvent.progress,
                            fromLeftEdge = backEvent.swipeEdge == BackEventCompat.EDGE_LEFT,
                        )
                    }
                    vm.commitTabPredictiveBackToHome()
                } catch (e: CancellationException) {
                    vm.cancelTabPredictiveBack()
                    throw e
                }
            }

            val proxyActions = remember(vm, navController) {
                ProxyScreenActions(
                    onBackClick = { vm.selectTab(MainTab.Home, smoothScroll = true) },
                    onSelectNode = { groupIndex, proxyName ->
                        vm.onProxySelectNode(groupIndex, proxyName, ::enqueueToast)
                    },
                    onUrlTest = { groupIndex ->
                        vm.onProxyUrlTest(groupIndex, ::enqueueToast)
                    },
                    onGroupSelected = { groupIndex, groupName ->
                        vm.onProxyGroupSelected(groupIndex, groupName)
                    },
                    onToggleExcludeNotSelectable = vm::onProxyToggleExcludeNotSelectable,
                    onSelectOverrideMode = { mode ->
                        vm.applyTunnelModeOverride(
                            targetMode = mode,
                            fromProxyMenu = true,
                            showToast = ::enqueueToast,
                        )
                    },
                    onSelectProxyLine = vm::onProxySelectLine,
                    onSelectProxySort = vm::onProxySelectSort,
                    onToggleHideTimeoutNodes = vm::onProxyToggleHideTimeoutNodes,
                    onOpenProfiles = { vm.selectTab(MainTab.Profiles, smoothScroll = true) },
                    onUnlockTestNode = { proxyName ->
                        navController.navigate(AppRoute.UnlockTest(proxyName = proxyName))
                    },
                    onOpenUnlockTest = {
                        navController.navigate(AppRoute.UnlockTest(proxyName = null))
                    },
                    onClearFixedNode = { groupIndex ->
                        vm.onProxyClearFixedNode(groupIndex, ::enqueueToast)
                    },
                )
            }

            val profilesActions = remember(
                vm,
                navController,
                activity,
                profileScanLauncher,
                profileExternalProviderLauncher,
            ) {
                ProfilesScreenActions(
                    onBackClick = { vm.selectTab(MainTab.Home, smoothScroll = true) },
                    onUpdateAllClick = { vm.onProfileUpdateAll(::enqueueToast) },
                    onCreateClick = { navController.navigate(AppRoute.NewProfile) },
                    onOpenCreateMenu = { vm.refreshExternalProfileProviders() },
                    onCreateFromFile = {
                        vm.onCreateBuiltInProfile(
                            type = Profile.Type.File,
                            onCreated = { uuid ->
                                navController.navigate(
                                    AppRoute.Properties(uuid.toString(), fromCreate = true)
                                )
                            },
                            showToast = ::enqueueToast,
                        )
                    },
                    onCreateFromUrl = {
                        vm.onCreateBuiltInProfile(
                            type = Profile.Type.Url,
                            onCreated = { uuid ->
                                navController.navigate(
                                    AppRoute.Properties(uuid.toString(), fromCreate = true)
                                )
                            },
                            showToast = ::enqueueToast,
                        )
                    },
                    onCreateFromQr = {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastProfileQrLaunchAtMs >= 800L) {
                            lastProfileQrLaunchAtMs = now
                            profileScanLauncher.launch(null)
                        }
                    },
                    onImportFromClipboard = {
                        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clipText = runCatching {
                            clipboard?.primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString()
                        }.getOrNull().orEmpty()
                        val parsed = parseProfileImportLink(clipText)
                        if (parsed == null) {
                            enqueueToast(
                                activity.getString(DesignR.string.clipboard_no_valid_subscription_url),
                                ToastDuration.Long,
                            )
                        } else {
                            vm.onCreateQrOrClipboardProfile(
                                url = parsed.url,
                                name = parsed.name,
                                onCreated = { uuid ->
                                    navController.navigate(
                                        AppRoute.Properties(uuid.toString(), fromCreate = true)
                                    )
                                },
                                showToast = ::enqueueToast,
                            )
                        }
                    },
                    onSelectExternalProvider = { provider ->
                        runCatching { profileExternalProviderLauncher.launch(provider.intent) }
                            .onFailure { toastHostState.showExceptionToast(activity, scope, it) }
                    },
                    onExternalProviderLongClick = { provider ->
                        vm.buildExternalAppDetailIntent(provider)?.let { detailIntent ->
                            runCatching { activity.startActivity(detailIntent) }
                        }
                    },
                    onProfileClick = { item ->
                        vm.onProfileClick(
                            item = item,
                            onEditProfile = { uuid ->
                                navController.navigate(AppRoute.Properties(uuid.toString()))
                            },
                            showToast = ::enqueueToast,
                        )
                    },
                    onUpdateProfile = { item ->
                        vm.onProfileUpdate(item, ::enqueueToast)
                    },
                    onEditProfile = { item ->
                        navController.navigate(AppRoute.Properties(item.uuid.toString()))
                    },
                    onDuplicateProfile = { item ->
                        vm.onProfileDuplicate(
                            item = item,
                            onNavigateProperties = { uuid ->
                                navController.navigate(AppRoute.Properties(uuid.toString()))
                            },
                            showToast = ::enqueueToast,
                        )
                    },
                    onShareQrCode = { item ->
                        vm.onProfileShareQrCode(item, activity, ::enqueueToast)
                    },
                    onDeleteProfile = { item ->
                        vm.onProfileDelete(item, activity, ::enqueueToast)
                    },
                )
            }

            MainShellScreen(
                state = vm.mainState,
                proxyTab = {
                    ProxyScreen(
                        state = vm.proxyState,
                        actions = proxyActions,
                    )
                },
                profilesTab = {
                    ProfilesScreen(
                        state = vm.profilesState,
                        actions = profilesActions,
                        updatingProfileUuids = vm.mainState.updatingProfileUuids,
                        externalProviders = vm.externalProfileProviders,
                    )
                },
                settingsTab = {
                    SettingsScreen(
                        state = vm.settingsState,
                        onRequest = { request ->
                            when (request) {
                                SettingsRequest.StartApp ->
                                    navController.navigate(AppRoute.AppSettings)
                                SettingsRequest.StartNetwork ->
                                    navController.navigate(AppRoute.NetworkSettings)
                                SettingsRequest.StartOverride ->
                                    navController.navigate(AppRoute.OverrideSettings)
                                SettingsRequest.StartMetaFeature ->
                                    navController.navigate(AppRoute.MetaFeatureSettings)
                                SettingsRequest.StartDnsQuery ->
                                    navController.navigate(AppRoute.DnsQuery())
                                SettingsRequest.FlushFakeIpCache ->
                                    vm.flushFakeIpCache(showToast = ::enqueueToast)
                                SettingsRequest.ClearDnsCache ->
                                    vm.clearDnsCache(showToast = ::enqueueToast)
                                SettingsRequest.StartHelp ->
                                    navController.navigate(AppRoute.Help)
                                SettingsRequest.CheckUpdate ->
                                    vm.checkUpdateManual(
                                        activity = activity,
                                        launchUnknownSourcesSettings = ::launchUnknownSources,
                                        showToast = ::enqueueToast,
                                    )
                                SettingsRequest.StartAbout ->
                                    vm.showAboutDialog(activity)
                            }
                        },
                    )
                },
                onHomeRequest = { request ->
                    when (request) {
                        MainHomeRequest.ToggleStatus ->
                            vm.toggleClashStatus(
                                launchVpnPrepare = ::launchVpnPrepare,
                                showToast = ::enqueueToast,
                            )
                        MainHomeRequest.OpenProxy -> {
                            val groupName = vm.mainState.nodeSummary.groupName
                            if (!groupName.isNullOrBlank()) {
                                vm.navigateToProxyGroup(groupName)
                            } else {
                                vm.selectTab(MainTab.Proxy, smoothScroll = true)
                            }
                        }
                        MainHomeRequest.OpenProfiles ->
                            vm.selectTab(MainTab.Profiles, smoothScroll = true)
                        MainHomeRequest.OpenSettings ->
                            vm.selectTab(MainTab.Settings, smoothScroll = true)
                        MainHomeRequest.OpenProviders ->
                            navController.navigate(AppRoute.Providers)
                        MainHomeRequest.OpenConnections ->
                            navController.navigate(AppRoute.Connections)
                        MainHomeRequest.OpenRules ->
                            navController.navigate(AppRoute.Rules)
                        MainHomeRequest.OpenUnlockTest ->
                            navController.navigate(AppRoute.UnlockTest(proxyName = null))
                        MainHomeRequest.OpenLogs -> {
                            if (LogcatService.running) {
                                navController.navigate(AppRoute.Logcat(fileName = null))
                            } else {
                                navController.navigate(AppRoute.Logs)
                            }
                        }
                        MainHomeRequest.SwitchModeRule ->
                            vm.applyTunnelModeOverride(TunnelState.Mode.Rule, fromProxyMenu = false, showToast = ::enqueueToast)
                        MainHomeRequest.SwitchModeGlobal ->
                            vm.applyTunnelModeOverride(TunnelState.Mode.Global, fromProxyMenu = false, showToast = ::enqueueToast)
                        MainHomeRequest.SwitchModeDirect ->
                            vm.applyTunnelModeOverride(TunnelState.Mode.Direct, fromProxyMenu = false, showToast = ::enqueueToast)
                    }
                },
                onTabSelect = { tab -> vm.selectTab(tab, smoothScroll = true) },
                onTabReselect = vm::onTabReselected,
                trafficFlow = vm.trafficFlow,
                predictiveBackController = vm.predictiveBackController,
            )
        }

        // ==================== 2. NewProfile（新建配置 + Quickie QR 扫码 + 剪贴板快速导入 + 外部提供方） ====================
        secondaryRoute<AppRoute.NewProfile> { backStackEntry ->
            val vm: NewProfileViewModel = viewModel(backStackEntry)
            // 记录最近一次扫码拉起时间，防止快速连点重复触发相机页
            var lastQrLaunchAtMs by remember { mutableStateOf(0L) }

            val scanLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
                when (result) {
                    is QRResult.QRSuccess -> {
                        val raw = result.content.rawValue
                            ?: result.content.rawBytes?.let { String(it) }.orEmpty()
                        val parsed = parseProfileImportLink(raw)
                        if (parsed == null) {
                            enqueueToast(
                                activity.getString(DesignR.string.invalid_url),
                                ToastDuration.Long,
                            )
                        } else {
                            vm.createQrProfile(parsed.url, parsed.name) { uuid ->
                                navController.navigate(AppRoute.Properties(uuid.toString(), fromCreate = true))
                            }
                        }
                    }
                    QRResult.QRUserCanceled -> Unit
                    QRResult.QRMissingPermission -> {
                        toastHostState.showExceptionToast(
                            activity,
                            scope,
                            activity.getString(DesignR.string.import_from_qr_no_permission),
                        )
                    }
                    is QRResult.QRError -> {
                        toastHostState.showExceptionToast(
                            activity,
                            scope,
                            activity.getString(DesignR.string.import_from_qr_exception),
                        )
                    }
                }
            }

            val externalProviderLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
                val uri = result.data?.data ?: return@rememberLauncherForActivityResult
                val initialName = result.data?.getStringExtra(Intents.EXTRA_NAME)
                vm.createExternalProfile(uri, initialName) { uuid ->
                    navController.navigate(AppRoute.Properties(uuid.toString(), fromCreate = true))
                }
            }

            NewProfileScreen(
                providers = vm.providers,
                onBackClick = { navigateUpOrFinish() },
                onProviderClick = { provider ->
                    when (provider) {
                        is ProfileProvider.File -> vm.createBuiltInProfile(Profile.Type.File) { uuid ->
                            navController.navigate(AppRoute.Properties(uuid.toString(), fromCreate = true))
                        }
                        is ProfileProvider.Url -> vm.createBuiltInProfile(Profile.Type.Url) { uuid ->
                            navController.navigate(AppRoute.Properties(uuid.toString(), fromCreate = true))
                        }
                        is ProfileProvider.QR -> {
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastQrLaunchAtMs >= 800L) {
                                lastQrLaunchAtMs = now
                                scanLauncher.launch(null)
                            }
                        }
                        is ProfileProvider.External -> {
                            runCatching { externalProviderLauncher.launch(provider.intent) }
                                .onFailure { toastHostState.showExceptionToast(activity, scope, it) }
                        }
                    }
                },
                onExternalLongClick = { provider ->
                    vm.buildExternalAppDetailIntent(provider)?.let { detailIntent ->
                        runCatching { activity.startActivity(detailIntent) }
                    }
                },
                onImportFromClipboardClick = {
                    val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clipText = runCatching {
                        clipboard?.primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString()
                    }.getOrNull().orEmpty()
                    val parsed = parseProfileImportLink(clipText)
                    if (parsed == null) {
                        enqueueToast(
                            activity.getString(DesignR.string.clipboard_no_valid_subscription_url),
                            ToastDuration.Long,
                        )
                    } else {
                        vm.createQrProfile(parsed.url, parsed.name) { uuid ->
                            navController.navigate(AppRoute.Properties(uuid.toString(), fromCreate = true))
                        }
                    }
                },
            )
        }

        // ==================== 3. Properties（配置属性编辑 + 提交校验 + 未保存拦截） ====================
        secondaryRoute<AppRoute.Properties> { backStackEntry ->
            val vm: PropertiesViewModel = viewModel(backStackEntry)

            LaunchedEffect(vm.shouldClose) {
                if (vm.shouldClose) {
                    navigateUpOrFinish()
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                vm.onHostStopped()
            }

            fun requestExit() {
                if (vm.processing) return
                if (!vm.hasUnsavedChanges) {
                    navigateUpOrFinish()
                    return
                }
                scope.launch {
                    if (vm.requestExitWithoutSaving(activity)) {
                        navigateUpOrFinish()
                    }
                }
            }

            // 有模态弹窗（例如提交进度框、未保存退出确认框）打开时让弹窗层优先接管返回键
            val hasActiveModal = LocalLiquidModalHostState.current.currentModal != null
            BackHandler(enabled = (vm.processing || vm.hasUnsavedChanges) && !hasActiveModal) {
                requestExit()
            }

            PropertiesScreen(
                profile = vm.profile,
                processing = vm.processing,
                onBackClick = ::requestExit,
                onCommitClick = {
                    vm.verifyAndCommit(
                        activityContext = activity,
                        onShowToast = { resId ->
                            enqueueToast(activity.getString(resId), ToastDuration.Long)
                        },
                        onShowException = { err ->
                            toastHostState.showExceptionToast(activity, scope, err)
                        },
                        onCommitted = {
                            if (vm.fromCreate) {
                                val popped = navController.popBackStack<AppRoute.NewProfile>(inclusive = true)
                                if (!popped) {
                                    navigateUpOrFinish()
                                }
                            } else {
                                navigateUpOrFinish()
                            }
                        },
                    )
                },
                onEditNameClick = { vm.editName(activity) },
                onEditUrlClick = { vm.editUrl(activity) },
                onEditAgeSecretKeyClick = { vm.editAgeSecretKey(activity) },
                onEditIntervalClick = { vm.editInterval(activity) },
                onBrowseFilesClick = {
                    val uuid = vm.profileUuid ?: return@PropertiesScreen
                    if (!vm.processing) {
                        vm.markFilesVisited()
                        navController.navigate(AppRoute.Files(uuid.toString()))
                    }
                },
                fromCreate = vm.fromCreate,
            )
        }

        // ==================== 4. Files（配置文件浏览 + 子目录预见式返回） ====================
        secondaryRoute<AppRoute.Files> { backStackEntry ->
            val vm: FilesViewModel = viewModel(backStackEntry)

            LaunchedEffect(vm.shouldClose) {
                if (vm.shouldClose) {
                    navigateUpOrFinish()
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                vm.onForegroundChanged(true)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                vm.onForegroundChanged(false)
            }

            val openFileLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                vm.refresh()
            }

            var pendingImportTarget by remember { mutableStateOf<File?>(null) }
            val importFileLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                val target = pendingImportTarget
                pendingImportTarget = null
                if (uri != null) {
                    vm.importFile(
                        activityContext = activity,
                        targetFile = target,
                        uri = uri,
                        onSuccess = { msg -> enqueueToast(msg, ToastDuration.Short) },
                        onError = { err -> toastHostState.showExceptionToast(activity, scope, err) },
                    )
                }
            }

            var pendingExportTarget by remember { mutableStateOf<File?>(null) }
            val exportFileLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("text/plain")
            ) { uri: Uri? ->
                val target = pendingExportTarget
                pendingExportTarget = null
                if (uri != null && target != null) {
                    vm.exportFile(
                        file = target,
                        uri = uri,
                        onSuccess = { msg -> enqueueToast(msg, ToastDuration.Short) },
                        onError = { err -> toastHostState.showExceptionToast(activity, scope, err) },
                    )
                }
            }

            // 处于子目录时启用跟手预见式返回缩放反馈；回到根目录时自动交还系统跨页预见式返回动画
            val predictiveProgress = remember { Animatable(0f) }
            var predictiveFromLeft by remember { mutableStateOf(true) }
            val maxShiftPx = with(LocalDensity.current) { 18.dp.toPx() }

            // 有模态弹窗（例如文件操作菜单、删除确认框）打开时交由弹窗层处理返回键，避免底层子目录触发预见式返回动画
            val hasActiveModal = LocalLiquidModalHostState.current.currentModal != null
            PredictiveBackHandler(enabled = !vm.currentInBaseDir && !hasActiveModal) { progressFlow ->
                try {
                    progressFlow.collect { backEvent ->
                        predictiveFromLeft = backEvent.swipeEdge == BackEventCompat.EDGE_LEFT
                        predictiveProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
                    }
                    predictiveProgress.snapTo(0f)
                    vm.popDirectory()
                } catch (e: CancellationException) {
                    predictiveProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 160, easing = LinearOutSlowInEasing),
                    )
                    throw e
                }
            }

            FilesScreen(
                files = vm.files,
                currentInBaseDir = vm.currentInBaseDir,
                configurationEditable = vm.configurationEditable,
                currentTimeMs = vm.currentTimeMs,
                onBackClick = {
                    if (!vm.popDirectory()) {
                        navigateUpOrFinish()
                    }
                },
                onNewFileClick = {
                    pendingImportTarget = null
                    importFileLauncher.launch("*/*")
                },
                onOpenFile = { file ->
                    runCatching { openFileLauncher.launch(vm.buildOpenFileIntent(file)) }
                        .onFailure { toastHostState.showExceptionToast(activity, scope, it) }
                },
                onOpenDirectory = vm::openDirectory,
                onImportFile = { file ->
                    pendingImportTarget = file
                    importFileLauncher.launch("*/*")
                },
                onExportFile = { file ->
                    pendingExportTarget = file
                    exportFileLauncher.launch(file.name)
                },
                onRenameFile = { file ->
                    vm.renameFile(
                        activityContext = activity,
                        file = file,
                        onSuccess = { msg -> enqueueToast(msg, ToastDuration.Short) },
                        onError = { err -> toastHostState.showExceptionToast(activity, scope, err) },
                    )
                },
                onDeleteFile = { file ->
                    vm.deleteFile(
                        activityContext = activity,
                        file = file,
                        onSuccess = { msg -> enqueueToast(msg, ToastDuration.Short) },
                        onError = { err -> toastHostState.showExceptionToast(activity, scope, err) },
                    )
                },
                breadcrumbs = vm.breadcrumbs,
                onBreadcrumbClick = vm::navigateToBreadcrumb,
                modifier = Modifier.graphicsLayer {
                    val p = predictiveProgress.value
                    if (p > 0.0001f) {
                        val scale = 1f - 0.05f * p
                        scaleX = scale
                        scaleY = scale
                        translationX = (if (predictiveFromLeft) 1f else -1f) * maxShiftPx * p
                    }
                },
            )
        }

        // ==================== 5. Providers（外部资源提供者） ====================
        secondaryRoute<AppRoute.Providers> { backStackEntry ->
            val vm: ProvidersViewModel = viewModel(backStackEntry)

            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                vm.onForegroundChanged(true)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                vm.onForegroundChanged(false)
            }

            ProvidersScreen(
                items = vm.items,
                currentTimeMs = vm.currentTimeMs,
                onBackClick = { navigateUpOrFinish() },
                onUpdateAllClick = {
                    vm.updateAll(
                        onSummary = { msg -> enqueueToast(msg, ToastDuration.Short) },
                        onError = { errorMsg ->
                            toastHostState.showExceptionToast(activity, scope, errorMsg)
                        },
                    )
                },
                onUpdateItemClick = { index ->
                    vm.updateItem(index) { errorMsg ->
                        toastHostState.showExceptionToast(activity, scope, errorMsg)
                    }
                },
            )
        }

        // ==================== 6. AppSettings（应用设置） ====================
        secondaryRoute<AppRoute.AppSettings> {
            val clashRunning by ClashRuntimeBus.clashRunning.collectAsStateWithLifecycle()
            val glassTier = LocalGlassRenderTier.current
            val srvStore = remember(activity) { ServiceStore(activity) }
            val behavior = remember(activity) {
                object : Behavior {
                    override var autoRestart: Boolean
                        get() {
                            val status = activity.packageManager.getComponentEnabledSetting(
                                RestartReceiver::class.componentName
                            )
                            return status == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        }
                        set(value) {
                            val status = if (value) {
                                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            } else {
                                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                            }
                            activity.packageManager.setComponentEnabledSetting(
                                RestartReceiver::class.componentName,
                                status,
                                PackageManager.DONT_KILL_APP,
                            )
                        }
                }
            }

            val cachedSwitchStates = rememberSavedSwitchStates()
            val controller = remember(activity, uiStore, srvStore, behavior, cachedSwitchStates) {
                buildAppSettingsPreferenceController(
                    scope = scope,
                    context = activity,
                    uiStore = uiStore,
                    srvStore = srvStore,
                    behavior = behavior,
                    running = clashRunning,
                    onHideIconChange = { hide ->
                        val newState = if (hide) {
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                        } else {
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        }
                        activity.packageManager.setComponentEnabledSetting(
                            activity.mainActivityAlias,
                            newState,
                            PackageManager.DONT_KILL_APP,
                        )
                    },
                    onHideFromRecentsChange = onHideFromRecentsChanged,
                    onStartBackgroundSettings = {
                        navController.navigate(AppRoute.BackgroundSettings)
                    },
                    cachedSwitchStates = cachedSwitchStates,
                )
            }

            LaunchedEffect(clashRunning) {
                controller.updateClashRunning(clashRunning)
            }
            LaunchedEffect(glassTier) {
                controller.refreshBackgroundSummary()
            }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                controller.refreshBackgroundSummary()
            }

            AppSettingsScreen(
                screenState = controller.state,
                onBackClick = { navigateUpOrFinish() },
            )
        }

        // ==================== 7. NetworkSettings（网络设置） ====================
        secondaryRoute<AppRoute.NetworkSettings> {
            val clashRunning by ClashRuntimeBus.clashRunning.collectAsStateWithLifecycle()
            val srvStore = remember(activity) { ServiceStore(activity) }

            val cachedSwitchStates = rememberSavedSwitchStates()
            val controller = remember(activity, uiStore, srvStore, cachedSwitchStates) {
                buildNetworkSettingsPreferenceController(
                    scope = scope,
                    context = activity,
                    uiStore = uiStore,
                    srvStore = srvStore,
                    running = clashRunning,
                    onStartAccessControlList = {
                        navController.navigate(AppRoute.AccessControl)
                    },
                    cachedSwitchStates = cachedSwitchStates,
                )
            }

            LaunchedEffect(clashRunning) {
                controller.updateClashRunning(clashRunning)
            }

            NetworkSettingsScreen(
                screenState = controller.state,
                onBackClick = { navigateUpOrFinish() },
            )
        }

        // ==================== 8. AccessControl（访问控制应用包列表） ====================
        secondaryRoute<AppRoute.AccessControl> { backStackEntry ->
            val vm: AccessControlViewModel = viewModel(backStackEntry)

            AccessControlScreen(
                apps = vm.apps,
                selectedPackages = vm.selectedPackages,
                isLoading = vm.isLoading,
                filterSystemAppsChecked = vm.filterSystemAppsChecked,
                sort = vm.sort,
                reverse = vm.reverse,
                onBackClick = { navigateUpOrFinish() },
                onTogglePackage = vm::togglePackage,
                onSelectAll = vm::selectAll,
                onSelectNone = vm::selectNone,
                onSelectInvert = vm::selectInvert,
                onFilterSystemAppsChange = vm::setFilterSystemApps,
                onSortChange = vm::setSortMode,
                onReverseChange = vm::setReverseOrder,
                onImportClipboard = {
                    vm.importClipboard { message ->
                        enqueueToast(message, ToastDuration.Long)
                    }
                },
                onExportClipboard = {
                    vm.exportClipboard { message ->
                        enqueueToast(message, ToastDuration.Short)
                    }
                },
            )
        }

        // ==================== 9. OverrideSettings（覆写设置） ====================
        secondaryRoute<AppRoute.OverrideSettings> { backStackEntry ->
            val vm: OverrideSettingsViewModel = viewModel(backStackEntry)
            val configuration = vm.configuration
            if (configuration != null) {
                val screenState = remember(configuration, activity) {
                    buildOverrideSettingsPreferenceState(
                        scope = scope,
                        context = activity,
                        configuration = configuration,
                        onConfigChanged = vm::notifyConfigChanged,
                    )
                }
                OverrideSettingsScreen(
                    screenState = screenState,
                    onBackClick = { navigateUpOrFinish() },
                    onResetClick = {
                        vm.requestReset(activity) {
                            navigateUpOrFinish()
                        }
                    },
                )
            } else {
                SettingsLoadingOrErrorScreen(
                    title = stringResource(DesignR.string.override),
                    isLoading = vm.isLoading,
                    errorMessage = vm.loadError,
                    onBackClick = { navigateUpOrFinish() },
                    onRetryClick = vm::reload,
                )
            }
        }

        // ==================== 10. MetaFeatureSettings（Meta 特性 + Age 密钥 + GeoX 导入） ====================
        secondaryRoute<AppRoute.MetaFeatureSettings> { backStackEntry ->
            val vm: MetaFeatureSettingsViewModel = viewModel(backStackEntry)
            var pendingGeoType by remember { mutableStateOf<MetaFeatureGeoImportType?>(null) }

            val geoImportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                val importType = pendingGeoType
                pendingGeoType = null
                // 用户直接返回取消文件选择器时 uri 为 null，不再误报“导入失败”
                if (uri != null && importType != null) {
                    vm.importGeoFile(activity, uri, importType) { message ->
                        enqueueToast(message, ToastDuration.Long)
                    }
                }
            }

            val configuration = vm.configuration
            if (configuration != null) {
                val controller = remember(configuration, activity) {
                    buildMetaFeatureSettingsPreferenceController(
                        scope = scope,
                        context = activity,
                        configuration = configuration,
                        onImportGeoFile = { type ->
                            pendingGeoType = type
                            geoImportLauncher.launch("*/*")
                        },
                        onUpdateGeoDatabase = { target ->
                            vm.updateGeoDatabases(target) { message ->
                                enqueueToast(message, ToastDuration.Long)
                            }
                        },
                        onCopiedToast = {
                            enqueueToast(activity.getString(DesignR.string.copied), ToastDuration.Short)
                        },
                        onConfigChanged = vm::notifyConfigChanged,
                    )
                }

                LaunchedEffect(
                    controller,
                    vm.geoDatabaseItems,
                    vm.isLoadingGeoStatus,
                    vm.updatingGeoTarget,
                ) {
                    controller.syncGeoDatabaseState(
                        items = vm.geoDatabaseItems,
                        isLoading = vm.isLoadingGeoStatus,
                        updatingTarget = vm.updatingGeoTarget,
                    )
                }

                MetaFeatureSettingsScreen(
                    screenState = controller.state,
                    onBackClick = { navigateUpOrFinish() },
                    onResetClick = {
                        vm.requestReset(
                            activityContext = activity,
                            onConfirmed = { navigateUpOrFinish() },
                            onShowToast = { message ->
                                enqueueToast(message, ToastDuration.Short)
                            },
                        )
                    },
                    isUpdatingGeo = vm.updatingGeoTarget != null,
                )
            } else {
                SettingsLoadingOrErrorScreen(
                    title = stringResource(DesignR.string.meta_features),
                    isLoading = vm.isLoading,
                    errorMessage = vm.loadError,
                    onBackClick = { navigateUpOrFinish() },
                    onRetryClick = vm::reload,
                )
            }
        }

        // ==================== 11. BackgroundSettings（外观与液态玻璃渲染档位） ====================
        secondaryRoute<AppRoute.BackgroundSettings>(frostedForTextPage = false) { backStackEntry ->
            val vm: BackgroundSettingsViewModel = viewModel(backStackEntry)

            BackgroundSettingsScreen(
                state = vm.uiState,
                onBackClick = { navigateUpOrFinish() },
                onSelectGlassTier = vm::selectGlassTier,
            )
        }

        // ==================== 13. Logs（历史日志列表） ====================
        secondaryRoute<AppRoute.Logs> { backStackEntry ->
            val vm: LogsViewModel = viewModel(backStackEntry)

            LaunchedEffect(Unit) {
                vm.refresh()
            }
            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                vm.refresh()
            }

            LogsScreen(
                logs = vm.logs,
                onBackClick = { navigateUpOrFinish() },
                onStartLogcat = {
                    navController.navigate(AppRoute.Logcat(fileName = null)) {
                        popUpTo<AppRoute.Logs> { inclusive = true }
                    }
                },
                onDeleteAll = { vm.requestDeleteAll(activity) },
                onOpenFile = { file ->
                    navController.navigate(AppRoute.Logcat(fileName = file.fileName))
                },
                fileSizes = vm.logFileSizes,
            )
        }

        // ==================== 14. Logcat（实时捕捉 / 历史日志查看与导出） ====================
        secondaryRoute<AppRoute.Logcat> { backStackEntry ->
            val vm: LogcatViewModel = viewModel(backStackEntry)

            LaunchedEffect(vm.invalidFile) {
                if (vm.invalidFile) {
                    enqueueToast(
                        activity.getString(DesignR.string.invalid_log_file),
                        ToastDuration.Long,
                    )
                    navigateUpOrFinish()
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                vm.onForegroundChanged(true)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                vm.onForegroundChanged(false)
            }

            val exportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("text/plain")
            ) { uri: Uri? ->
                if (uri != null) {
                    vm.exportToUri(
                        activityContext = activity,
                        uri = uri,
                        onExported = {
                            enqueueToast(
                                activity.getString(DesignR.string.file_exported),
                                ToastDuration.Long,
                            )
                        },
                        onError = { err ->
                            toastHostState.showExceptionToast(activity, scope, err)
                        },
                    )
                }
            }

            LogcatScreen(
                streaming = vm.streaming,
                entries = vm.entries,
                streamUpdateToken = vm.streamUpdateToken,
                onBackClick = { navigateUpOrFinish() },
                onCloseClick = {
                    vm.stopStreaming {
                        navController.navigate(AppRoute.Logs) {
                            popUpTo<AppRoute.Logcat> { inclusive = true }
                        }
                    }
                },
                onDeleteClick = {
                    vm.deleteLocalFile(activity) {
                        navigateUpOrFinish()
                    }
                },
                onExportClick = {
                    exportLauncher.launch(vm.exportFileName())
                },
                onCopyMessage = { msg ->
                    vm.copyMessage(msg)
                    enqueueToast(activity.getString(DesignR.string.copied), ToastDuration.Short)
                },
                totalEntryCount = vm.totalEntryCount,
                isPaused = vm.isPaused,
                searchQuery = vm.searchQuery,
                selectedLevels = vm.selectedLevels,
                onTogglePause = vm::togglePause,
                onSearchQueryChange = vm::updateSearchQuery,
                onToggleLevelFilter = vm::toggleLevelFilter,
                onClearFilters = vm::clearFilters,
            )
        }

        // ==================== 15. Help（帮助与开源链接） ====================
        secondaryRoute<AppRoute.Help> {
            val screenState = remember(activity) {
                buildHelpPreferenceState(
                    scope = scope,
                    context = activity,
                    openLink = { uri ->
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW).setData(uri)) }
                    },
                )
            }
            HelpScreen(
                screenState = screenState,
                onBackClick = { navigateUpOrFinish() },
            )
        }

        // ==================== 16. AppCrashed（崩溃诊断日志） ====================
        secondaryRoute<AppRoute.AppCrashed> { backStackEntry ->
            val vm: AppCrashedViewModel = viewModel(backStackEntry)

            AppCrashedScreen(
                logs = vm.logs,
                isLoading = vm.isLoading,
                onBackClick = { navigateUpOrFinish() },
                onCopyLogs = {
                    if (vm.copyLogs()) {
                        enqueueToast(activity.getString(DesignR.string.copied), ToastDuration.Short)
                    }
                },
                onShareLogs = { vm.shareLogs(activity) },
                onRestartApp = { vm.restartApp(activity) },
            )
        }

        // ==================== 17. ApkBroken（ABI 缺失提示） ====================
        secondaryRoute<AppRoute.ApkBroken> {
            val screenState = remember(activity) {
                buildApkBrokenPreferenceState(
                    scope = scope,
                    context = activity,
                    onOpenUrl = { url ->
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW).setData(Uri.parse(url))) }
                    },
                )
            }
            ApkBrokenScreen(
                screenState = screenState,
                onBackClick = { navigateUpOrFinish() },
            )
        }

        // ==================== 17. UnlockTest（流媒体与 AI 解锁测试） ====================
        secondaryRoute<AppRoute.UnlockTest> { backStackEntry ->
            val vm: UnlockTestViewModel = viewModel(backStackEntry)
            var hasResumedOnce by remember { mutableStateOf(false) }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                if (hasResumedOnce) {
                    vm.refreshTargets()
                } else {
                    hasResumedOnce = true
                }
            }
            val actions = remember(vm, navController) {
                UnlockTestScreenActions(
                    onBack = ::navigateUpOrFinish,
                    onStartCheckAll = vm::startCheckAll,
                    onCancelCheck = vm::cancelCheck,
                    onCheckSingle = vm::checkSingle,
                    onSelectTarget = vm::selectTarget,
                    onRefreshTargets = vm::refreshTargets,
                )
            }
            UnlockTestScreen(
                state = vm.uiState,
                actions = actions,
            )
        }

        // ==================== 18. Connections（实时连接监控） ====================
        secondaryRoute<AppRoute.Connections> {
            ConnectionsRoute(
                onBack = ::navigateUpOrFinish,
                onOpenDnsQuery = { domain ->
                    navController.navigate(AppRoute.DnsQuery(initialDomain = domain.trim()))
                },
            )
        }

        // ==================== 19. Rules（分流规则查看与单条启停） ====================
        secondaryRoute<AppRoute.Rules> {
            RulesRoute(
                onBack = ::navigateUpOrFinish,
            )
        }

        // ==================== 20. DnsQuery（内置 DNS 查询诊断） ====================
        secondaryRoute<AppRoute.DnsQuery> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.DnsQuery>()
            DnsQueryRoute(
                initialDomain = route.initialDomain,
                onBack = ::navigateUpOrFinish,
            )
        }
    }
}

/**
 * 随路由返回栈保存设置页最近一次读取/切换的开关状态，避免从子页返回重建组合时先短暂显示为关闭态再跳变回开启态。
 */
@Composable
private fun rememberSavedSwitchStates(): MutableMap<String, Boolean> {
    return rememberSaveable(
        saver = mapSaver(
            save = { it.toMap() },
            restore = { restored ->
                mutableMapOf<String, Boolean>().apply {
                    restored.forEach { (key, value) ->
                        if (value is Boolean) {
                            put(key, value)
                        }
                    }
                }
            },
        )
    ) {
        mutableMapOf()
    }
}

/**
 * 注册自带不透明壁纸底面的二级路由：
 * - 新页面从左往右全屏滑入时完整遮盖下层旧页面，杜绝卡片透底重叠；
 * - 各自携带对应路由的文字柔光底膜，返回滑出时干净显露下层页面，无需全局底膜做色彩过渡。
 */
private inline fun <reified T : AppRoute> NavGraphBuilder.secondaryRoute(
    frostedForTextPage: Boolean = true,
    crossinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T> { backStackEntry ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            LiquidWallpaperLayer(
                frostedForTextPage = frostedForTextPage,
                wallBackdrop = null,
            )
            content(backStackEntry)
        }
    }
}

/**
 * 覆写设置 / Meta 特性等需要异步从服务拉取配置的二级页过渡壳层：
 * 始终保留带返回按钮的 [LiquidTopBar]，加载中展示进度卡，失败时展示原因与重试按钮，彻底消除白屏。
 */
@Composable
private fun SettingsLoadingOrErrorScreen(
    title: String,
    isLoading: Boolean,
    errorMessage: String?,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlassCard(
                shape = ContinuousRoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
            ) {
                if (isLoading || errorMessage.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            strokeWidth = 2.4.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(DesignR.string.loading),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(DesignR.string.load_failed_message, errorMessage),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LiquidCapsuleButton(
                            text = stringResource(DesignR.string.retry),
                            onClick = onRetryClick,
                            emphasized = true,
                        )
                    }
                }
            }
        }

        LiquidTopBar(
            title = title,
            onBackClick = onBackClick,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        )
    }
}
