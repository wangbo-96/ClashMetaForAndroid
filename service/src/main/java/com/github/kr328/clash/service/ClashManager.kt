package com.github.kr328.clash.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.getSystemService
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.*
import com.github.kr328.clash.service.data.Imported
import com.github.kr328.clash.service.data.ImportedDao
import com.github.kr328.clash.service.data.Selection
import com.github.kr328.clash.service.data.SelectionDao
import com.github.kr328.clash.service.remote.IClashManager
import com.github.kr328.clash.service.remote.ILogObserver
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.service.util.importedDir
import com.github.kr328.clash.service.util.resolveDns
import com.github.kr328.clash.service.util.sendOverrideChanged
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
        return Clash.queryGroup(name, proxySort)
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
        return Clash.patchSelector(group, name).also {
            val current = store.activeProfile ?: return@also

            if (it) {
                SelectionDao().setSelected(Selection(current, group, name))
            } else {
                SelectionDao().removeSelected(current, group)
            }
        }
    }

    override fun patchOverride(slot: Clash.OverrideSlot, configuration: ConfigurationOverride) {
        Clash.patchOverride(slot, configuration)

        context.sendOverrideChanged()
    }

    override fun clearOverride(slot: Clash.OverrideSlot) {
        Clash.clearOverride(slot)
    }

    override suspend fun healthCheck(group: String) {
        return Clash.healthCheck(group).await()
    }

    override suspend fun updateProvider(type: Provider.Type, name: String) {
        return Clash.updateProvider(type, name).await()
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

            // 离线直连模式与在线模式保持一致，不展示代理策略组
            if (resolveOfflineMode(active) == TunnelState.Mode.Direct) {
                return@runBlocking emptyList()
            }

            Clash.queryOfflineGroupNames(
                active.profileDir,
                excludeNotSelectable,
                active.ageSecretKey
            )
        }
    }

    /**
     * 离线查询当前激活配置的指定代理分组，并结合数据库已保存记录填回当前选中的节点名。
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
                return@runBlocking group
            }

            // 优先使用用户已持久化的选择记录；若无记录或节点已不存在，回退到分组默认首个节点。
            val savedNow = SelectionDao().querySelections(active.imported.uuid)
                .firstOrNull { it.proxy == name }
                ?.selected
            val resolvedNow = when {
                savedNow != null && group.proxies.any { it.name == savedNow } -> savedNow
                group.now.isNotBlank() && group.proxies.any { it.name == group.now } -> group.now
                else -> group.proxies.first().name
            }

            group.copy(now = resolvedNow)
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