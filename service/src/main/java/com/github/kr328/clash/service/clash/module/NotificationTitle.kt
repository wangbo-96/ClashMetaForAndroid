package com.github.kr328.clash.service.clash.module

import android.content.Context
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.ProxyGroup
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.service.R
import com.github.kr328.clash.service.StatusProvider

private const val MAX_NESTED_GROUP_DEPTH = 8

/**
 * 通知栏标题展示信息，包含配置名称与当前生效节点名称，便于在不同通知状态下灵活排版。
 */
internal data class NotificationTitleInfo(
    val profileName: String,
    val nodeLabel: String?,
) {
    /**
     * 合并后的单行标题（例如「节点名 · 配置名」）；无节点信息时仅返回配置名称。
     */
    val combinedTitle: String
        get() = if (nodeLabel.isNullOrBlank()) {
            profileName
        } else {
            "$nodeLabel · $profileName"
        }
}

/**
 * 读取当前配置名称与生效节点名称，供动态和静态通知模块复用。
 */
internal fun resolveNotificationTitleInfo(context: Context): NotificationTitleInfo {
    val profileName = StatusProvider.currentProfile
        ?.takeIf { it.isNotBlank() }
        ?: context.getString(R.string.notification_not_selected)

    return NotificationTitleInfo(
        profileName = profileName,
        nodeLabel = resolveActiveNodeLabel(context),
    )
}

/**
 * 解析当前生效节点展示名称，规则与首页「当前节点」卡片保持一致：
 * - 直连模式：返回本地化的「直连模式」文案；
 * - 全局模式：从 GLOBAL 分组出发向下追踪；
 * - 规则等其他模式：优先定位首个手动 Selector 分组，避免误选前置的 URLTest/Fallback 自动分组；
 * - 沿嵌套子策略组最多向下追踪 8 层，取最终落地节点的展示名。
 */
internal fun resolveActiveNodeLabel(context: Context): String? {
    // 配置正在加载并恢复持久化节点选择时暂不查询，避免读到过渡状态
    if (ConfigurationModule.isRestoringSelections) {
        return null
    }

    return try {
        val mode = Clash.queryTunnelState().mode
        if (mode == TunnelState.Mode.Direct) {
            return context.getString(R.string.notification_direct_mode)
        }

        val allGroupNames = Clash.queryGroupNames(false)
        if (allGroupNames.isEmpty()) {
            return null
        }

        // 单次解析内缓存已查询分组，避免重复跨 JNI 序列化同一策略组
        val groupCache = HashMap<String, ProxyGroup>()
        fun loadGroup(groupName: String): ProxyGroup {
            return groupCache.getOrPut(groupName) {
                Clash.queryGroup(groupName, ProxySort.Default)
            }
        }

        var resolvedPrimaryGroup: String? = null
        if (mode == TunnelState.Mode.Global && allGroupNames.contains("GLOBAL")) {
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

        for (depth in 0 until MAX_NESTED_GROUP_DEPTH) {
            if (!visited.add(traceGroupName)) {
                break
            }

            val group = loadGroup(traceGroupName)
            val selectedName = group.now.takeIf { it.isNotBlank() }
                ?: group.proxies.firstOrNull()?.name
                ?: break
            val selectedProxy = group.proxies.firstOrNull { it.name == selectedName }

            resolvedNodeName = selectedProxy?.title?.takeIf { it.isNotBlank() } ?: selectedName

            val isNestedGroup = (selectedProxy?.isGroup == true || selectedName in groupNameSet) &&
                selectedName !in visited
            if (isNestedGroup) {
                traceGroupName = selectedName
            } else {
                break
            }
        }

        resolvedNodeName?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.w("Resolve notification active node failed", e)
        null
    }
}
