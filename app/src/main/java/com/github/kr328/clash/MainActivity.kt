package com.github.kr328.clash

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.view.WindowCompat
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.github.kr328.clash.common.compat.isAllowForceDarkCompat
import com.github.kr328.clash.common.compat.isSystemBarsTranslucentCompat
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.bridge.ClashException
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.components.LiquidModalHost
import com.github.kr328.clash.design.compose.components.LiquidToastHost
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.components.rememberLiquidModalHostState
import com.github.kr328.clash.design.compose.components.rememberLiquidToastHostState
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.LiquidModalRegistry
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.glass.LiquidBackdropContainer
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.navigation.AppRoute
import com.github.kr328.clash.navigation.ClashNavHost
import com.github.kr328.clash.navigation.DeepLinkTarget
import com.github.kr328.clash.navigation.isFrostedTextRoute
import com.github.kr328.clash.navigation.isMainShellRoute
import com.github.kr328.clash.navigation.parseDeepLinkTarget
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.util.withProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

private data class PendingDeepLink(
    val id: Long,
    val target: DeepLinkTarget,
)

/**
 * 全应用唯一主 UI 宿主 Activity（Single-Activity + Navigation Compose + iOS 26 液态玻璃）：
 * - 零 `Activity.recreate()`：深浅色模式、背景预设、莫奈强调色、玻璃档位与“最近任务隐藏”均实时响应；
 * - 全应用共享 Layer 0 静止壁纸（`wallBackdrop`）、Layer 1 `ClashNavHost` 与 Layer 3 单一 `LiquidModalHost`/`LiquidToastHost`；
 * - 统一承接通知点击、深度链接（`properties`/`logcat`/`app_crashed`/`apk_broken`）及全局运行态 Toast。
 */
class MainActivity : ComponentActivity() {
    private val uiStore by lazy { UiStore(this) }
    private val deepLinkSeq = AtomicLong(1L)
    private val pendingDeepLinkState = mutableStateOf<PendingDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // 冷启动阶段尽早依据用户暗黑偏好切换窗口主题与底色，彻底消除 ForceDark 首帧白闪
        val initialIsNight = resolveInitialNightMode()
        setTheme(if (initialIsNight) R.style.BootstrapTheme_Dark else R.style.BootstrapTheme_Light)
        super.onCreate(savedInstanceState)

        syncApplicationNightMode(uiStore.darkMode)
        configureEdgeToEdgeWindow(initialIsNight)
        applyExcludeFromRecents(uiStore.hideFromRecents)

        val initialDeepLink = if (savedInstanceState == null) parseDeepLinkTarget(intent) else null
        val startDestination: AppRoute = when (initialDeepLink) {
            is DeepLinkTarget.ReplaceRoot -> initialDeepLink.route
            is DeepLinkTarget.PushOverMain, null -> AppRoute.Main()
        }
        if (initialDeepLink is DeepLinkTarget.PushOverMain) {
            pendingDeepLinkState.value = PendingDeepLink(deepLinkSeq.getAndIncrement(), initialDeepLink)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val requestPermissionLauncher = registerForActivityResult(RequestPermission()) { _ -> }
            if (ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setupShortcuts()

        setContent {
            ClashLiquidTheme(uiStore = uiStore) {
                val navController = rememberNavController()
                val modalHostState = rememberLiquidModalHostState()
                val toastHostState = rememberLiquidToastHostState()
                val scope = rememberCoroutineScope()
                val view = LocalView.current

                val isNight = LocalIsNight.current
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = backStackEntry?.destination

                val isOnMainRoute = isMainShellRoute(currentDestination)
                val isDenseTextRoute = isFrostedTextRoute(currentDestination)

                // 实时同步状态栏/导航栏图标亮暗态，并在 Android 12+ 同步系统应用夜间模式以消除下次冷启动闪烁
                LaunchedEffect(isNight, view) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    val lightBars = !isNight
                    controller.isAppearanceLightStatusBars = lightBars
                    controller.isAppearanceLightNavigationBars = lightBars
                    syncApplicationNightMode(uiStore.darkMode)
                }

                // 全局唯一 Layer 3 模态宿主注册（供 suspend 弹窗工具直达当前页面树）
                DisposableEffect(this@MainActivity, modalHostState) {
                    LiquidModalRegistry.register(this@MainActivity, modalHostState)
                    onDispose {
                        LiquidModalRegistry.unregister(this@MainActivity, modalHostState)
                    }
                }

                // 处理冷启动与 onNewIntent 传入的深度链接路由跳转
                val pendingDeepLink = pendingDeepLinkState.value
                LaunchedEffect(pendingDeepLink, navController) {
                    val event = pendingDeepLink ?: return@LaunchedEffect
                    pendingDeepLinkState.value = null
                    when (val target = event.target) {
                        is DeepLinkTarget.PushOverMain -> {
                            navigateAvoidingStaleTop(navController, target.route)
                        }
                        is DeepLinkTarget.ReplaceRoot -> {
                            navController.navigate(target.route) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                }

                // 全局运行态 Toast：Clash 异常停止（含详情弹窗）与后台配置更新完成/失败（含快捷编辑跳转）
                LaunchedEffect(Unit) {
                    ClashRuntimeBus.events.collect { event ->
                        when (event) {
                            is ClashRuntimeEvent.ClashStop -> {
                                val cause = event.cause
                                if (!cause.isNullOrBlank()) {
                                    toastHostState.showExceptionToast(
                                        this@MainActivity,
                                        scope,
                                        ClashException(cause),
                                    )
                                }
                            }
                            is ClashRuntimeEvent.ProfileUpdateCompleted -> {
                                val uuid = event.uuid ?: return@collect
                                scope.launch {
                                    val name = try {
                                        withProfile { queryByUUID(uuid)?.name }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.w("Query updated profile failed: $uuid", e)
                                        null
                                    }
                                    toastHostState.enqueue(
                                        message = getString(
                                            DesignR.string.toast_profile_updated_complete,
                                            name.orEmpty(),
                                        ),
                                        duration = ToastDuration.Long,
                                    )
                                }
                            }
                            is ClashRuntimeEvent.ProfileUpdateFailed -> {
                                val uuid = event.uuid ?: return@collect
                                scope.launch {
                                    val name = try {
                                        withProfile { queryByUUID(uuid)?.name }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.w("Query failed profile failed: $uuid", e)
                                        null
                                    }
                                    val displayName = name?.takeIf { it.isNotBlank() }
                                        ?: getString(DesignR.string.profile)
                                    val reasonText = event.reason?.takeIf { it.isNotBlank() }
                                        ?: getString(DesignR.string.error)
                                    // 提示栏点击“详情”展开完整可滚动错误弹窗，避免长报错被 3 行 Toast 截断，同时保留快捷编辑入口
                                    toastHostState.enqueue(
                                        message = getString(
                                            DesignR.string.toast_profile_updated_failed,
                                            displayName,
                                            reasonText,
                                        ),
                                        duration = ToastDuration.Long,
                                        actionLabel = getString(DesignR.string.detail),
                                        onAction = {
                                            scope.launch {
                                                val action = this@MainActivity.showLiquidAlertDialog(
                                                    title = getString(
                                                        DesignR.string.profile_update_failed_dialog_title,
                                                        displayName,
                                                    ),
                                                    message = reasonText,
                                                    positiveText = getString(DesignR.string.edit),
                                                    negativeText = getString(DesignR.string.close),
                                                    cancelable = true,
                                                )
                                                if (action == AlertDialogAction.Positive) {
                                                    navigateAvoidingStaleTop(
                                                        navController,
                                                        AppRoute.Properties(uuid.toString()),
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                }

                // 密集文字/设置二级页中性透明底膜（零模糊）：叠加在共享静止壁纸之上，零双份壁纸渲染开销
                val textRouteScrim by animateColorAsState(
                    targetValue = if (isDenseTextRoute) {
                        if (isNight) Color(0x2E0B0E14) else Color(0x38FFFFFF)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 200),
                    label = "route_text_veil_color",
                )

                val toastBottomOffset by animateDpAsState(
                    targetValue = if (isOnMainRoute) 92.dp else 20.dp,
                    animationSpec = tween(durationMillis = 200),
                    label = "toast_bottom_offset",
                )

                CompositionLocalProvider(
                    LocalLiquidModalHostState provides modalHostState,
                    LocalLiquidToastHostState provides toastHostState,
                ) {
                    LiquidBackdropContainer(
                        frostedForTextPage = false,
                        overlay = {
                            LiquidModalHost(hostState = modalHostState)
                            LiquidToastHost(
                                hostState = toastHostState,
                                bottomOffset = toastBottomOffset,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        },
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (textRouteScrim.alpha > 0.001f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(textRouteScrim)
                                )
                            }

                            ClashNavHost(
                                navController = navController,
                                startDestination = startDestination,
                                activity = this@MainActivity,
                                uiStore = uiStore,
                                toastHostState = toastHostState,
                                onHideFromRecentsChanged = ::applyExcludeFromRecents,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val target = parseDeepLinkTarget(intent)
        if (target != null) {
            pendingDeepLinkState.value = PendingDeepLink(deepLinkSeq.getAndIncrement(), target)
        }
    }

    override fun onStart() {
        super.onStart()
        ClashRuntimeBus.attach()
    }

    override fun onResume() {
        super.onResume()
        ClashRuntimeBus.syncClashRunning()
    }

    override fun onStop() {
        syncApplicationNightMode(uiStore.darkMode)
        ClashRuntimeBus.detach()
        super.onStop()
    }

    private fun navigateAvoidingStaleTop(
        navController: NavHostController,
        route: AppRoute,
    ) {
        val currentEntry = navController.currentBackStackEntry
        val currentDest = currentEntry?.destination
        val sameTopRoute = when (route) {
            is AppRoute.Properties ->
                currentDest?.hasRoute<AppRoute.Properties>() == true &&
                    runCatching { currentEntry.toRoute<AppRoute.Properties>().uuid }.getOrNull() == route.uuid
            is AppRoute.Logcat ->
                currentDest?.hasRoute<AppRoute.Logcat>() == true &&
                    runCatching { currentEntry.toRoute<AppRoute.Logcat>().fileName }.getOrNull() == route.fileName
            is AppRoute.Files ->
                currentDest?.hasRoute<AppRoute.Files>() == true &&
                    runCatching { currentEntry.toRoute<AppRoute.Files>().uuid }.getOrNull() == route.uuid
            else -> false
        }
        if (sameTopRoute) return
        // 带参目标不使用 launchSingleTop，避免在栈顶同类型不同参数时复用旧 ViewModel 与旧参数
        navController.navigate(route)
    }

    private fun resolveInitialNightMode(): Boolean {
        return when (uiStore.darkMode) {
            DarkMode.ForceDark -> true
            DarkMode.ForceLight -> false
            DarkMode.Auto -> {
                val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightMask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun syncApplicationNightMode(darkMode: DarkMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val uiModeManager = getSystemService<UiModeManager>() ?: return
        val targetMode = when (darkMode) {
            DarkMode.ForceDark -> UiModeManager.MODE_NIGHT_YES
            DarkMode.ForceLight -> UiModeManager.MODE_NIGHT_NO
            DarkMode.Auto -> UiModeManager.MODE_NIGHT_AUTO
        }
        try {
            uiModeManager.setApplicationNightMode(targetMode)
        } catch (e: Exception) {
            Log.w("Sync application night mode failed: $darkMode", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun configureEdgeToEdgeWindow(initialIsNight: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.isAllowForceDarkCompat = false
        window.isSystemBarsTranslucentCompat = true
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        val windowBgColor = if (initialIsNight) 0xFF0B0E14.toInt() else 0xFFEEF1F5.toInt()
        window.setBackgroundDrawable(ColorDrawable(windowBgColor))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !initialIsNight
        controller.isAppearanceLightNavigationBars = !initialIsNight
    }

    private fun applyExcludeFromRecents(hide: Boolean) {
        getSystemService<ActivityManager>()?.appTasks?.forEach { task ->
            task.setExcludeFromRecents(hide)
        }
    }

    private fun setupShortcuts() {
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
}
