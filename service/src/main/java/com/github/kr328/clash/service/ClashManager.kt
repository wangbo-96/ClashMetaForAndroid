package com.github.kr328.clash.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.getSystemService
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.*
import com.github.kr328.clash.service.clash.module.ConfigurationModule
import com.github.kr328.clash.service.data.Imported
import com.github.kr328.clash.service.data.ImportedDao
import com.github.kr328.clash.service.data.Selection
import com.github.kr328.clash.service.data.SelectionDao
import com.github.kr328.clash.service.remote.IClashManager
import com.github.kr328.clash.service.remote.ILogObserver
import com.github.kr328.clash.service.remote.IUnlockObserver
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.service.util.importedDir
import com.github.kr328.clash.service.util.resolveDns
import com.github.kr328.clash.service.util.sendOverrideChanged
import com.github.kr328.clash.service.util.sendProxyChanged
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ReceiveChannel
import java.io.File

class ClashManager(private val context: Context) : IClashManager,
    CoroutineScope by CoroutineScope(Dispatchers.IO) {
    private val store = ServiceStore(context)
    private var logReceiver: ReceiveChannel<LogMessage>? = null

    override fun queryTunnelState(): TunnelState {
        if (StatusProvider.serviceRunning) {
            return Clash.queryTunnelState()
        }

        // 服务未运行时内核处于默认空配置，改按覆写配置与当前激活配置解析离线生效模式
        return TunnelState(
            runBlocking(Dispatchers.IO) {
                resolveOfflineMode()
            }
        )
    }

    override fun queryTrafficTotal(): Long {
        return Clash.queryTrafficTotal()
    }

    override fun queryProxyGroupNames(excludeNotSelectable: Boolean): List<String> {
        return Clash.queryGroupNames(excludeNotSelectable)
    }

    override fun queryProxyGroup(name: String, proxySort: ProxySort): ProxyGroup {
        val group = Clash.queryGroup(name, proxySort)

        // Fallback 分组在固定节点失效后会被内核自动解锁（fixed 为空）；
        // 仅在服务运行且非配置加载恢复期间同步清理数据库残留记录，防止重启后复活死节点
        if (StatusProvider.serviceRunning &&
            !ConfigurationModule.isRestoringSelections &&
            group.type == "Fallback" &&
            group.fixed.isEmpty()
        ) {
            val current = store.activeProfile
            if (current != null) {
                try {
                    SelectionDao().removeSelected(current, name)
                } catch (e: Exception) {
                    Log.w("Cleanup unlocked fallback selection failed: $name", e)
                }
            }
        }

        return group
    }

    override fun queryConfiguration(): UiConfiguration {
        return Clash.queryConfiguration()
    }

    override fun queryProviders(): ProviderList {
        return ProviderList(Clash.queryProviders())
    }

    override fun queryOverride(slot: Clash.OverrideSlot): ConfigurationOverride {
        return Clash.queryOverride(slot)
    }

    override fun patchSelector(group: String, name: String): Boolean {
        val patched = Clash.patchSelector(group, name)
        val current = store.activeProfile
        if (current != null) {
            if (patched) {
                SelectionDao().setSelected(Selection(current, group, name))
            } else {
                SelectionDao().removeSelected(current, group)
            }
        }

        // 服务运行时同步发送节点变更广播，使通知栏立即刷新节点名称
        if (patched && StatusProvider.serviceRunning) {
            context.sendProxyChanged()
        }

        return patched
    }

    /**
     * 取消策略组的手动固定节点并恢复自动选择，成功时同步清理数据库中的持久化记录。
     */
    override fun clearSelector(group: String): Boolean {
        if (group.isBlank()) {
            return false
        }

        val cleared = Clash.clearSelector(group)
        if (!cleared) {
            return false
        }

        val current = store.activeProfile
        if (current != null) {
            SelectionDao().removeSelected(current, group)
        }

        // 恢复自动选择后节点可能立即切换，通知通知栏刷新
        if (StatusProvider.serviceRunning) {
            context.sendProxyChanged()
        }

        return true
    }

    override fun patchOverride(slot: Clash.OverrideSlot, configuration: ConfigurationOverride) {
        Clash.patchOverride(slot, configuration)

        context.sendOverrideChanged()
    }

    override fun clearOverride(slot: Clash.OverrideSlot) {
        Clash.clearOverride(slot)
    }

    override suspend fun healthCheck(group: String) {
        Clash.healthCheck(group).await()

        // 延迟测速可能触发 URLTest/Fallback 自动切换节点，完成后通知通知栏刷新
        if (StatusProvider.serviceRunning) {
            context.sendProxyChanged()
        }
    }

    override suspend fun updateProvider(type: Provider.Type, name: String) {
        Clash.updateProvider(type, name).await()

        // 更新外部资源后可用节点可能变化，完成后通知通知栏刷新
        if (StatusProvider.serviceRunning) {
            context.sendProxyChanged()
        }
    }

    override fun setLogObserver(observer: ILogObserver?) {
        synchronized(this) {
            logReceiver?.apply {
                cancel()

                Clash.forceGc()
            }

            if (observer != null) {
                logReceiver = Clash.subscribeLogcat().also { c ->
                    launch {
                        try {
                            while (isActive) {
                                observer.newItem(c.receive())
                            }
                        } catch (e: CancellationException) {
                            // intended behavior
                            // ignore
                        } catch (e: Exception) {
                            Log.w("UI crashed", e)
                        } finally {
                            withContext(NonCancellable) {
                                c.cancel()

                                Clash.forceGc()
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 离线查询当前激活配置的代理分组名列表（不修改服务启动状态，不调用 hub.ApplyConfig）。
     */
    override fun queryOfflineProxyGroupNames(excludeNotSelectable: Boolean): List<String> {
        return runBlocking(Dispatchers.IO) {
            val active = resolveActiveOfflineProfile() ?: return@runBlocking emptyList()

            // Direct 模式下也允许离线查看代理策略组，与在线模式保持一致
            Clash.queryOfflineGroupNames(
                active.profileDir,
                excludeNotSelectable,
                active.ageSecretKey
            )
        }
    }

    /**
     * 离线查询当前激活配置的指定代理分组，并按分组类型回填数据库已保存的选择与固定状态。
     */
    override fun queryOfflineProxyGroup(name: String, proxySort: ProxySort): ProxyGroup {
        return runBlocking(Dispatchers.IO) {
            val active = resolveActiveOfflineProfile()
                ?: return@runBlocking ProxyGroup("Unknown", emptyList(), "")

            val group = Clash.queryOfflineGroup(
                active.profileDir,
                name,
                proxySort,
                active.ageSecretKey
            )
            if (group.proxies.isEmpty()) {
                return@runBlocking group.copy(fixed = "")
            }

            // 负载均衡策略组不支持手动固定，保持默认 now 且 fixed 为空，不用 SelectionDao 覆盖
            if (group.type == "LoadBalance") {
                return@runBlocking group.copy(fixed = "")
            }

            val defaultNow = when {
                group.now.isNotBlank() && group.proxies.any { it.name == group.now } -> group.now
                else -> group.proxies.first().name
            }

            val savedNow = SelectionDao().querySelections(active.imported.uuid)
                .firstOrNull { it.proxy == name }
                ?.selected
            val validSavedNow = savedNow?.takeIf { candidate ->
                group.proxies.any { it.name == candidate }
            }

            when (group.type) {
                "URLTest", "Fallback" -> {
                    // 自动策略组存在有效持久化节点时，离线视图回填为已固定状态；否则保持自动默认节点
                    if (validSavedNow != null) {
                        group.copy(now = validSavedNow, fixed = validSavedNow)
                    } else {
                        group.copy(now = defaultNow, fixed = "")
                    }
                }

                "Selector" -> {
                    // 手动策略组维持现有逻辑，fixed 保持空串
                    group.copy(now = validSavedNow ?: defaultNow, fixed = "")
                }

                else -> {
                    group.copy(now = defaultNow, fixed = "")
                }
            }
        }
    }

    /**
     * 离线预选代理节点：直接持久化到 SelectionDao，供下次启动服务时由 ConfigurationModule 自动应用。
     */
    override fun patchOfflineSelector(group: String, name: String): Boolean {
        if (group.isBlank() || name.isBlank()) {
            return false
        }

        return runBlocking(Dispatchers.IO) {
            val active = resolveActiveOfflineProfile() ?: return@runBlocking false

            try {
                SelectionDao().setSelected(Selection(active.imported.uuid, group, name))
                true
            } catch (e: Exception) {
                Log.w("Patch offline selector failed: $group -> $name", e)
                false
            }
        }
    }

    /**
     * 离线取消策略组的手动固定节点：从 SelectionDao 删除对应持久化记录。
     */
    override fun clearOfflineSelector(group: String): Boolean {
        if (group.isBlank()) {
            return false
        }

        return runBlocking(Dispatchers.IO) {
            val current = store.activeProfile ?: return@runBlocking false

            try {
                SelectionDao().removeSelected(current, group)
                true
            } catch (e: Exception) {
                Log.w("Clear offline selector failed: $group", e)
                false
            }
        }
    }

    /**
     * 离线对当前激活配置的指定分组发起直连代理协议 URLTest 测速。
     */
    override suspend fun offlineHealthCheck(group: String) {
        if (group.isBlank()) {
            return
        }

        val active = withContext(Dispatchers.IO) {
            resolveActiveOfflineProfile()
        } ?: return

        // 仅在服务未运行时主动同步系统 DNS，避免干扰在线状态下的 NetworkObserveModule。
        syncOfflineSystemDnsIfNeeded()

        Clash.offlineHealthCheck(
            active.profileDir,
            group,
            active.ageSecretKey
        ).await()
    }

    /**
     * 发起流媒体与 AI 平台解锁检测，并通过 observer 实时回推单项检测结果。
     */
    override suspend fun checkMediaUnlock(
        taskId: String,
        proxyName: String?,
        serviceIds: List<String>,
        observer: IUnlockObserver?
    ) {
        if (!StatusProvider.serviceRunning) {
            throw IllegalStateException("Clash service is not running")
        }

        try {
            Clash.checkMediaUnlock(taskId, proxyName, serviceIds) { item ->
                try {
                    observer?.onItem(item)
                } catch (e: Exception) {
                    Log.w("Dispatch unlock item failed", e)
                }
            }.await()
        } catch (e: CancellationException) {
            Clash.cancelMediaUnlock(taskId)
            throw e
        }
    }

    /**
     * 按任务 ID 主动中止正在进行的流媒体解锁检测。
     */
    override fun cancelMediaUnlock(taskId: String) {
        Clash.cancelMediaUnlock(taskId)
    }

    private data class ActiveOfflineProfile(
        val imported: Imported,
        val profileDir: File,
        val ageSecretKey: String?,
    )

    private suspend fun resolveActiveOfflineProfile(): ActiveOfflineProfile? {
        val activeUuid = store.activeProfile ?: return null
        val active = ImportedDao().queryByUUID(activeUuid) ?: return null
        val profileDir = context.importedDir.resolve(active.uuid.toString())
        if (!profileDir.isDirectory || !profileDir.resolve("config.yaml").isFile) {
            return null
        }

        return ActiveOfflineProfile(
            imported = active,
            profileDir = profileDir,
            ageSecretKey = active.ageSecretKey?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * 解析服务未运行时的有效代理模式：
     * 优先会话覆写，其次持久化覆写，最后回退到当前激活配置的顶层 mode 字段或默认规则模式。
     */
    private suspend fun resolveOfflineMode(preloadedActive: ActiveOfflineProfile? = null): TunnelState.Mode {
        val sessionMode = Clash.queryOverride(Clash.OverrideSlot.Session).mode
        if (sessionMode != null) {
            return sessionMode
        }

        val persistMode = Clash.queryOverride(Clash.OverrideSlot.Persist).mode
        if (persistMode != null) {
            return persistMode
        }

        val active = preloadedActive ?: resolveActiveOfflineProfile() ?: return TunnelState.Mode.Rule
        return readProfileConfigMode(active.profileDir.resolve("config.yaml")) ?: TunnelState.Mode.Rule
    }

    /**
     * 从配置文件顶层读取默认 mode 字段（忽略缩进子项与注释），供未覆写模式时展示准确离线状态。
     */
    private fun readProfileConfigMode(configFile: File): TunnelState.Mode? {
        if (!configFile.isFile) {
            return null
        }

        return try {
            configFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
                var isFirstLine = true
                for (rawLine in lines) {
                    val line = if (isFirstLine) {
                        isFirstLine = false
                        rawLine.removePrefix("\uFEFF")
                    } else {
                        rawLine
                    }

                    // 仅匹配顶层 mode 键，跳过空行、注释行与带缩进的子级配置
                    if (line.isEmpty() || line[0].isWhitespace() || line[0] == '#') {
                        continue
                    }

                    val colonIndex = line.indexOf(':')
                    if (colonIndex <= 0) {
                        continue
                    }

                    val key = line.substring(0, colonIndex).trim()
                    if (!key.equals("mode", ignoreCase = true)) {
                        continue
                    }

                    val normalizedValue = line.substring(colonIndex + 1)
                        .substringBefore('#')
                        .trim()
                        .removeSurrounding("\"")
                        .removeSurrounding("'")
                        .trim()
                        .lowercase()

                    return@useLines when (normalizedValue) {
                        "direct" -> TunnelState.Mode.Direct
                        "global" -> TunnelState.Mode.Global
                        "rule" -> TunnelState.Mode.Rule
                        else -> null
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.w("Read offline profile mode failed: ${configFile.absolutePath}", e)
            null
        }
    }

    private fun syncOfflineSystemDnsIfNeeded() {
        if (StatusProvider.serviceRunning) {
            return
        }

        val connectivity = context.getSystemService<ConnectivityManager>() ?: return
        val dnsList = try {
            queryActiveSystemDns(connectivity)
        } catch (e: Exception) {
            Log.w("Query active system DNS failed", e)
            emptyList()
        }

        // 若获取到系统网络 DNS 则同步至内核；为空时传空列表，由 mihomo SystemResolver 回退到内置 defaultNS。
        Clash.notifyDnsChanged(dnsList)
    }

    private fun queryActiveSystemDns(connectivity: ConnectivityManager): List<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val active = connectivity.activeNetwork
            if (active != null) {
                val capabilities = connectivity.getNetworkCapabilities(active)
                if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    val dns = connectivity.resolveDns(active)
                    if (dns.isNotEmpty()) {
                        return dns
                    }
                }
            }
        }

        @Suppress("DEPRECATION")
        val networks = connectivity.allNetworks
        for (network in networks) {
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                continue
            }
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                continue
            }
            val dns = connectivity.resolveDns(network)
            if (dns.isNotEmpty()) {
                return dns
            }
        }

        return emptyList()
    }
}