package com.github.kr328.clash.navigation

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.github.kr328.clash.design.compose.components.LiquidToastHostState
import com.github.kr328.clash.design.compose.screen.accesscontrol.AccessControlScreen
import com.github.kr328.clash.design.compose.screen.background.BackgroundCropScreen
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
import com.github.kr328.clash.design.compose.screen.preference.buildMetaFeatureSettingsPreferenceState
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
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalBackgroundVersion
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
import com.github.kr328.clash.ui.logs.LogcatViewModel
import com.github.kr328.clash.ui.logs.LogsViewModel
import com.github.kr328.clash.ui.main.MainTabViewModel
import com.github.kr328.clash.ui.profile.FilesViewModel
import com.github.kr328.clash.ui.profile.NewProfileViewModel
import com.github.kr328.clash.ui.profile.PropertiesViewModel
import com.github.kr328.clash.ui.profile.ProvidersViewModel
import com.github.kr328.clash.ui.settings.AccessControlViewModel
import com.github.kr328.clash.ui.settings.BackgroundCropViewModel
import com.github.kr328.clash.ui.settings.BackgroundSettingsViewModel
import com.github.kr328.clash.ui.settings.MetaFeatureSettingsViewModel
import com.github.kr328.clash.ui.settings.OverrideSettingsViewModel
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

private const val KEY_CROP_APPLIED = "crop_applied"

/**
 * 全应用单 Activity 类型安全导航图（承载 17 个 [AppRoute] / 全部 20 个界面）：
 * 共享单一静止壁纸层与单一 Layer 3 模态/Toast 宿主，使用 Compose `rememberLauncherForActivityResult`
 * 与 `PredictiveBackHandler` 完整承接原 19 个 Activity 的全部系统交互与返回动效。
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

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            fadeIn(tween(210)) + slideInHorizontally(tween(240)) { it / 8 }
        },
        exitTransition = {
            fadeOut(tween(160))
        },
        popEnterTransition = {
            fadeIn(tween(200))
        },
        popExitTransition = {
            fadeOut(tween(170)) + slideOutHorizontally(tween(220)) { it / 8 }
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
                vm.onReturnToMain()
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

            // 非首页页签时启用系统预见式返回，跟手缩放平移并回到首页；回到首页后自动交还系统返回桌面动画
            PredictiveBackHandler(enabled = vm.mainState.currentTab != MainTab.Home) { progressFlow ->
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

            val proxyActions = remember(vm) {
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
                )
            }

            val profilesActions = remember(vm, navController, activity) {
                ProfilesScreenActions(
                    onBackClick = { vm.selectTab(MainTab.Home, smoothScroll = true) },
                    onUpdateAllClick = { vm.onProfileUpdateAll(::enqueueToast) },
                    onCreateClick = { navController.navigate(AppRoute.NewProfile) },
                    onProfileClick = { item ->
                        vm.onProfileClick(
                            item = item,
                            onEditProfile = { uuid ->
                                navController.navigate(AppRoute.Properties(uuid.toString()))
                            },
                            showToast = ::enqueueToast,
                        )
                    },
                    onUpdateProfile = vm::onProfileUpdate,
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
                    onDeleteProfile = vm::onProfileDelete,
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
                    )
                },
                settingsTab = {
                    SettingsScreen(
                        state = vm.settingsState,
                        onRequest = { request ->
                            when (request) {
                                SettingsRequest.StartBackground ->
                                    navController.navigate(AppRoute.BackgroundSettings)
                                SettingsRequest.StartApp ->
                                    navController.navigate(AppRoute.AppSettings)
                                SettingsRequest.StartNetwork ->
                                    navController.navigate(AppRoute.NetworkSettings)
                                SettingsRequest.StartOverride ->
                                    navController.navigate(AppRoute.OverrideSettings)
                                SettingsRequest.StartMetaFeature ->
                                    navController.navigate(AppRoute.MetaFeatureSettings)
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
                        MainHomeRequest.OpenProxy ->
                            vm.selectTab(MainTab.Proxy, smoothScroll = true)
                        MainHomeRequest.OpenProfiles ->
                            vm.selectTab(MainTab.Profiles, smoothScroll = true)
                        MainHomeRequest.OpenSettings ->
                            vm.selectTab(MainTab.Settings, smoothScroll = true)
                        MainHomeRequest.OpenProviders ->
                            navController.navigate(AppRoute.Providers)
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
            )
        }

        // ==================== 2. NewProfile（新建配置 + Quickie QR 扫码 + 外部提供方） ====================
        composable<AppRoute.NewProfile> { backStackEntry ->
            val vm: NewProfileViewModel = viewModel(backStackEntry)

            val scanLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
                when (result) {
                    is QRResult.QRSuccess -> {
                        val url = result.content.rawValue
                            ?: result.content.rawBytes?.let { String(it) }.orEmpty()
                        vm.createQrProfile(url) { uuid ->
                            navController.navigate(AppRoute.Properties(uuid.toString(), fromCreate = true))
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
                        is ProfileProvider.QR -> scanLauncher.launch(null)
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
            )
        }

        // ==================== 3. Properties（配置属性编辑 + 提交校验 + 未保存拦截） ====================
        composable<AppRoute.Properties> { backStackEntry ->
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

            BackHandler(enabled = vm.processing || vm.hasUnsavedChanges) {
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
                        navController.navigate(AppRoute.Files(uuid.toString()))
                    }
                },
            )
        }

        // ==================== 4. Files（配置文件浏览 + 子目录预见式返回） ====================
        composable<AppRoute.Files> { backStackEntry ->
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
                    vm.importFile(activity, target, uri) { err ->
                        toastHostState.showExceptionToast(activity, scope, err)
                    }
                }
            }

            var pendingExportTarget by remember { mutableStateOf<File?>(null) }
            val exportFileLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("text/plain")
            ) { uri: Uri? ->
                val target = pendingExportTarget
                pendingExportTarget = null
                if (uri != null && target != null) {
                    vm.exportFile(target, uri) { err ->
                        toastHostState.showExceptionToast(activity, scope, err)
                    }
                }
            }

            // 处于子目录时启用跟手预见式返回缩放反馈；回到根目录时自动交还系统跨页预见式返回动画
            val predictiveProgress = remember { Animatable(0f) }
            var predictiveFromLeft by remember { mutableStateOf(true) }
            val maxShiftPx = with(LocalDensity.current) { 18.dp.toPx() }

            PredictiveBackHandler(enabled = !vm.currentInBaseDir) { progressFlow ->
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
                    vm.renameFile(activity, file) { err ->
                        toastHostState.showExceptionToast(activity, scope, err)
                    }
                },
                onDeleteFile = { file ->
                    vm.deleteFile(file) { err ->
                        toastHostState.showExceptionToast(activity, scope, err)
                    }
                },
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
        composable<AppRoute.Providers> { backStackEntry ->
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
                    vm.updateAll { errorMsg ->
                        toastHostState.showExceptionToast(activity, scope, errorMsg)
                    }
                },
                onUpdateItemClick = { index ->
                    vm.updateItem(index) { errorMsg ->
                        toastHostState.showExceptionToast(activity, scope, errorMsg)
                    }
                },
            )
        }

        // ==================== 6. AppSettings（应用设置） ====================
        composable<AppRoute.AppSettings> {
            val clashRunning by ClashRuntimeBus.clashRunning.collectAsStateWithLifecycle()
            val currentBackground = LocalAppBackground.current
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

            val controller = remember(activity, uiStore, srvStore, behavior) {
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
                )
            }

            LaunchedEffect(clashRunning) {
                controller.updateClashRunning(clashRunning)
            }
            LaunchedEffect(currentBackground) {
                controller.refreshBackgroundSummary()
            }

            AppSettingsScreen(
                screenState = controller.state,
                onBackClick = { navigateUpOrFinish() },
            )
        }

        // ==================== 7. NetworkSettings（网络设置） ====================
        composable<AppRoute.NetworkSettings> {
            val clashRunning by ClashRuntimeBus.clashRunning.collectAsStateWithLifecycle()
            val srvStore = remember(activity) { ServiceStore(activity) }

            val controller = remember(activity, uiStore, srvStore) {
                buildNetworkSettingsPreferenceController(
                    scope = scope,
                    context = activity,
                    uiStore = uiStore,
                    srvStore = srvStore,
                    running = clashRunning,
                    onStartAccessControlList = {
                        navController.navigate(AppRoute.AccessControl)
                    },
                )
            }

            LaunchedEffect(clashRunning) {
                controller.updateClashRunning(clashRunning)
            }

            // 运行态下展示常驻不可修改提示，离开网络设置页或停止服务时立即精准撤销，避免残留到主壳
            DisposableEffect(clashRunning) {
                val toastId = if (clashRunning) {
                    toastHostState.enqueue(
                        message = activity.getString(DesignR.string.options_unavailable),
                        duration = ToastDuration.Indefinite,
                    )
                } else {
                    null
                }
                onDispose {
                    if (toastId != null) {
                        toastHostState.dismiss(toastId)
                    }
                }
            }

            NetworkSettingsScreen(
                screenState = controller.state,
                onBackClick = { navigateUpOrFinish() },
            )
        }

        // ==================== 8. AccessControl（访问控制应用包列表） ====================
        composable<AppRoute.AccessControl> { backStackEntry ->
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
                onImportClipboard = vm::importClipboard,
                onExportClipboard = vm::exportClipboard,
            )
        }

        // ==================== 9. OverrideSettings（覆写设置） ====================
        composable<AppRoute.OverrideSettings> { backStackEntry ->
            val vm: OverrideSettingsViewModel = viewModel(backStackEntry)
            val configuration = vm.configuration
            if (configuration != null) {
                val screenState = remember(configuration, activity) {
                    buildOverrideSettingsPreferenceState(
                        scope = scope,
                        context = activity,
                        configuration = configuration,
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
            }
        }

        // ==================== 10. MetaFeatureSettings（Meta 特性 + Age 密钥 + GeoX 导入） ====================
        composable<AppRoute.MetaFeatureSettings> { backStackEntry ->
            val vm: MetaFeatureSettingsViewModel = viewModel(backStackEntry)
            var pendingGeoType by remember { mutableStateOf<MetaFeatureGeoImportType?>(null) }

            val geoImportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                val importType = pendingGeoType
                pendingGeoType = null
                if (importType != null) {
                    vm.importGeoFile(activity, uri, importType) { message ->
                        enqueueToast(message, ToastDuration.Long)
                    }
                }
            }

            val configuration = vm.configuration
            if (configuration != null) {
                val screenState = remember(configuration, activity) {
                    buildMetaFeatureSettingsPreferenceState(
                        scope = scope,
                        context = activity,
                        configuration = configuration,
                        onImportGeoFile = { type ->
                            pendingGeoType = type
                            geoImportLauncher.launch("*/*")
                        },
                        onCopiedToast = {
                            enqueueToast(activity.getString(DesignR.string.copied), ToastDuration.Short)
                        },
                    )
                }

                MetaFeatureSettingsScreen(
                    screenState = screenState,
                    onBackClick = { navigateUpOrFinish() },
                    onResetClick = {
                        vm.requestReset(activity) {
                            navigateUpOrFinish()
                        }
                    },
                )
            }
        }

        // ==================== 11. BackgroundSettings（背景设置 + 莫奈强调色 + 玻璃档位） ====================
        composable<AppRoute.BackgroundSettings> { backStackEntry ->
            val vm: BackgroundSettingsViewModel = viewModel(backStackEntry)
            val cropApplied by backStackEntry.savedStateHandle
                .getStateFlow(KEY_CROP_APPLIED, false)
                .collectAsStateWithLifecycle()

            LaunchedEffect(cropApplied) {
                if (cropApplied) {
                    backStackEntry.savedStateHandle[KEY_CROP_APPLIED] = false
                    vm.refreshState()
                    enqueueToast(
                        activity.getString(DesignR.string.background_applied),
                        ToastDuration.Short,
                    )
                }
            }

            val currentBg = LocalAppBackground.current
            val currentBgVersion = LocalBackgroundVersion.current
            LaunchedEffect(currentBg, currentBgVersion) {
                vm.refreshState()
            }

            val pickPhotoLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri: Uri? ->
                if (uri != null) {
                    navController.navigate(AppRoute.BackgroundCrop(uri.toString()))
                }
            }

            BackgroundSettingsScreen(
                state = vm.uiState,
                onBackClick = { navigateUpOrFinish() },
                onSelectPreset = vm::selectPreset,
                onPickCustomImage = {
                    pickPhotoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onSelectCustomAccent = vm::selectCustomAccent,
                onSelectGlassTier = vm::selectGlassTier,
            )
        }

        // ==================== 12. BackgroundCrop（全屏深色画布拖动缩放裁剪） ====================
        composable<AppRoute.BackgroundCrop> { backStackEntry ->
            val vm: BackgroundCropViewModel = viewModel(backStackEntry)

            LaunchedEffect(vm.loadFailed) {
                if (vm.loadFailed) {
                    enqueueToast(
                        activity.getString(DesignR.string.background_image_load_failed),
                        ToastDuration.Long,
                    )
                    navigateUpOrFinish()
                }
            }

            BackgroundCropScreen(
                cropState = vm.cropState,
                saving = vm.saving,
                onCancel = { navigateUpOrFinish() },
                onConfirm = {
                    vm.saveCroppedResult(
                        onSaved = {
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.set(KEY_CROP_APPLIED, true)
                            navigateUpOrFinish()
                        },
                        onError = {
                            enqueueToast(
                                activity.getString(DesignR.string.background_image_save_failed),
                                ToastDuration.Long,
                            )
                        },
                    )
                },
            )
        }

        // ==================== 13. Logs（历史日志列表） ====================
        composable<AppRoute.Logs> { backStackEntry ->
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
            )
        }

        // ==================== 14. Logcat（实时捕捉 / 历史日志查看与导出） ====================
        composable<AppRoute.Logcat> { backStackEntry ->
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
                    vm.deleteLocalFile {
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
            )
        }

        // ==================== 15. Help（帮助与开源链接） ====================
        composable<AppRoute.Help> {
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
        composable<AppRoute.AppCrashed> { backStackEntry ->
            val vm: AppCrashedViewModel = viewModel(backStackEntry)

            AppCrashedScreen(
                logs = vm.logs,
                onBackClick = { navigateUpOrFinish() },
                onCopyLogs = {
                    if (vm.copyLogs()) {
                        enqueueToast(activity.getString(DesignR.string.copied), ToastDuration.Short)
                    }
                },
            )
        }

        // ==================== 17. ApkBroken（ABI 缺失提示） ====================
        composable<AppRoute.ApkBroken> {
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
    }
}
