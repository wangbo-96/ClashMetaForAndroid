package com.github.kr328.clash.navigation

import android.content.Intent
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.util.uuid
import kotlinx.serialization.Serializable

/**
 * 单 Activity Navigation Compose 全量类型安全路由表（Main 4 页签 + 全部二级路由）。
 */
@Serializable
sealed interface AppRoute {
    @Serializable
    data class Main(val initialTab: Int = 0) : AppRoute

    @Serializable
    data object NewProfile : AppRoute

    @Serializable
    data class Properties(val uuid: String, val fromCreate: Boolean = false) : AppRoute

    @Serializable
    data class Files(val uuid: String) : AppRoute

    @Serializable
    data object Providers : AppRoute

    @Serializable
    data class UnlockTest(val proxyName: String? = null) : AppRoute

    @Serializable
    data object Connections : AppRoute

    @Serializable
    data object Rules : AppRoute

    @Serializable
    data class DnsQuery(val initialDomain: String = "") : AppRoute

    @Serializable
    data object AppSettings : AppRoute

    @Serializable
    data object NetworkSettings : AppRoute

    @Serializable
    data object AccessControl : AppRoute

    @Serializable
    data object OverrideSettings : AppRoute

    @Serializable
    data object MetaFeatureSettings : AppRoute

    @Serializable
    data object BackgroundSettings : AppRoute

    @Serializable
    data object Logs : AppRoute

    @Serializable
    data class Logcat(val fileName: String? = null) : AppRoute

    @Serializable
    data object Help : AppRoute

    @Serializable
    data object AppCrashed : AppRoute

    @Serializable
    data object ApkBroken : AppRoute
}

/**
 * 外部通知、深度链接或崩溃守护拉起 [com.github.kr328.clash.MainActivity] 时的目标路由解析结果。
 */
sealed interface DeepLinkTarget {
    data class PushOverMain(val route: AppRoute) : DeepLinkTarget
    data class ReplaceRoot(val route: AppRoute) : DeepLinkTarget
}

/**
 * 从启动或 `onNewIntent` 的 [Intent] 中解析深度链接目标路由。
 */
fun parseDeepLinkTarget(intent: Intent?): DeepLinkTarget? {
    if (intent == null) return null
    return when (intent.getStringExtra(Intents.EXTRA_ROUTE)) {
        Intents.ROUTE_PROPERTIES -> {
            val uuid = intent.uuid ?: return null
            DeepLinkTarget.PushOverMain(AppRoute.Properties(uuid = uuid.toString(), fromCreate = false))
        }
        Intents.ROUTE_LOGCAT -> {
            DeepLinkTarget.PushOverMain(AppRoute.Logcat(fileName = null))
        }
        Intents.ROUTE_APP_CRASHED -> {
            DeepLinkTarget.ReplaceRoot(AppRoute.AppCrashed)
        }
        Intents.ROUTE_APK_BROKEN -> {
            DeepLinkTarget.ReplaceRoot(AppRoute.ApkBroken)
        }
        else -> null
    }
}

/**
 * 判断当前路由是否属于密集文字/设置二级页（在自定义相册图片或渐变壁纸上铺设柔光磨砂底膜确保对比度）。
 */
fun isFrostedTextRoute(destination: NavDestination?): Boolean {
    if (destination == null) return false
    return !destination.hasRoute<AppRoute.Main>() &&
        !destination.hasRoute<AppRoute.BackgroundSettings>()
}

/**
 * 判断当前路由是否为 4 页签主壳（用于动态切换 Layer 3 悬浮 Toast 底部避让高度）。
 */
fun isMainShellRoute(destination: NavDestination?): Boolean {
    if (destination == null) return true
    return destination.hasRoute<AppRoute.Main>()
}
