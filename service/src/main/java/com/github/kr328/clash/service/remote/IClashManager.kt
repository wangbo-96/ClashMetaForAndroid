package com.github.kr328.clash.service.remote

import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.*
import com.github.kr328.kaidl.BinderInterface

@BinderInterface
interface IClashManager {
    fun queryTunnelState(): TunnelState
    fun setTunnelMode(mode: TunnelState.Mode): Boolean
    fun queryTrafficNow(): Long
    fun queryTrafficTotal(): Long
    fun queryProxyGroupNames(excludeNotSelectable: Boolean): List<String>
    fun queryProxyGroup(name: String, proxySort: ProxySort): ProxyGroup
    fun queryConfiguration(): UiConfiguration
    fun queryProviders(): ProviderList

    fun patchSelector(group: String, name: String): Boolean
    fun clearSelector(group: String): Boolean

    suspend fun healthCheck(group: String)
    suspend fun updateProvider(type: Provider.Type, name: String)

    fun queryOverride(slot: Clash.OverrideSlot): ConfigurationOverride
    fun patchOverride(slot: Clash.OverrideSlot, configuration: ConfigurationOverride)
    fun clearOverride(slot: Clash.OverrideSlot)

    fun setLogObserver(observer: ILogObserver?)

    fun queryOfflineProxyGroupNames(excludeNotSelectable: Boolean): List<String>
    fun queryOfflineProxyGroup(name: String, proxySort: ProxySort): ProxyGroup
    fun patchOfflineSelector(group: String, name: String): Boolean
    fun clearOfflineSelector(group: String): Boolean
    suspend fun offlineHealthCheck(group: String)

    suspend fun checkMediaUnlock(
        taskId: String,
        proxyName: String?,
        serviceIds: List<String>,
        observer: IUnlockObserver?
    )

    fun cancelMediaUnlock(taskId: String)

    fun queryConnections(): ConnectionSnapshot
    fun closeConnection(id: String): Boolean
    fun closeAllConnections()
    fun queryRules(): RuleList
    fun setRuleDisabled(index: Int, disabled: Boolean): Boolean
    fun flushFakeIp(): Boolean
    fun clearDnsCache()
    suspend fun queryDns(name: String, recordType: String): DnsQueryResult
    suspend fun updateGeoDatabases(target: String)
    fun queryGeoDatabaseStatus(): GeoDatabaseStatus
}