package com.github.kr328.clash.core

import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.bridge.*
import com.github.kr328.clash.core.model.*
import com.github.kr328.clash.core.util.parseInetSocketAddress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.InetSocketAddress

object Clash {
    enum class OverrideSlot {
        Persist, Session
    }

    private val ConfigurationOverrideJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    // 内核诊断/监控 JSON 反序列化配置，兼容扩展字段与空值回退默认值
    private val CoreJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    // 解锁结果反序列化配置，忽略未来可能新增的扩展字段
    private val UnlockJson = Json {
        ignoreUnknownKeys = true
    }

    fun reset() {
        Bridge.nativeReset()
    }

    fun forceGc() {
        Bridge.nativeForceGc()
    }

    fun suspendCore(suspended: Boolean) {
        Bridge.nativeSuspend(suspended)
    }

    fun queryTunnelState(): TunnelState {
        val json = Bridge.nativeQueryTunnelState()

        return Json.decodeFromString(TunnelState.serializer(), json)
    }

    /**
     * 热切换内核运行模式（Rule / Global / Direct），不触发配置重载，也不修改覆写文件。
     */
    fun setTunnelMode(mode: TunnelState.Mode): Boolean {
        return Bridge.nativeSetTunnelMode(mode.name)
    }

    fun queryTrafficNow(): Traffic {
        return Bridge.nativeQueryTrafficNow()
    }

    fun queryTrafficTotal(): Traffic {
        return Bridge.nativeQueryTrafficTotal()
    }

    /**
     * 查询当前活跃连接列表、内存占用与累计上下行流量快照。
     */
    fun queryConnections(): ConnectionSnapshot {
        val raw = Bridge.nativeQueryConnections()
        return CoreJson.decodeFromString(ConnectionSnapshot.serializer(), raw)
    }

    /**
     * 按连接 ID 断开单条活跃连接；连接存在并已关闭时返回 true。
     */
    fun closeConnection(id: String): Boolean {
        return Bridge.nativeCloseConnection(id)
    }

    /**
     * 断开当前全部活跃连接。
     */
    fun closeAllConnections() {
        Bridge.nativeCloseAllConnections()
    }

    /**
     * 查询当前内核加载的分流规则列表及运行时命中统计。
     */
    fun queryRules(): RuleList {
        val raw = Bridge.nativeQueryRules()
        return CoreJson.decodeFromString(RuleList.serializer(), raw)
    }

    /**
     * 运行时动态禁用或恢复指定下标的分流规则（不触发配置重载）。
     */
    fun setRuleDisabled(index: Int, disabled: Boolean): Boolean {
        return Bridge.nativeSetRuleDisabled(index, disabled)
    }

    /**
     * 清理当前内核 FakeIP 映射缓存；清理成功返回 true。
     */
    fun flushFakeIp(): Boolean {
        return Bridge.nativeFlushFakeIp()
    }

    /**
     * 清理当前内核 DNS 缓存并重置上游 DNS 连接。
     */
    fun clearDnsCache() {
        Bridge.nativeClearDnsCache()
    }

    /**
     * 通过当前内核 DNS 引擎异步执行域名解析诊断（5 秒超时，支持 A/AAAA/CNAME/HTTPS/TXT/MX）。
     */
    fun queryDns(name: String, recordType: String = "A"): CompletableDeferred<DnsQueryResult> {
        return CompletableDeferred<DnsQueryResult>().apply {
            Bridge.nativeQueryDns(
                object : DnsQueryCallback {
                    override fun complete(resultJson: String) {
                        val parsed = try {
                            CoreJson.decodeFromString(DnsQueryResult.serializer(), resultJson)
                        } catch (e: Exception) {
                            Log.w("Decode DNS query result failed: $resultJson", e)
                            DnsQueryResult(
                                name = name,
                                queryType = recordType,
                                status = -1,
                                elapsedMs = 0L,
                                answers = emptyList(),
                                error = e.message ?: "decode dns result failed",
                            )
                        }
                        complete(parsed)
                    }
                },
                name,
                recordType,
            )
        }
    }

    /**
     * 异步在线更新指定 Geo 数据库（target 支持 "all" / "geoip" / "geosite" / "mmdb" / "asn"）。
     * 服务运行时优先经内核代理下载，未运行时自动回退直连下载；错误消息在 Go 侧已脱敏。
     */
    fun updateGeoDatabases(target: String = "all"): CompletableDeferred<Unit> {
        return CompletableDeferred<Unit>().apply {
            Bridge.nativeUpdateGeoDatabases(this, target)
        }
    }

    fun notifyDnsChanged(dns: List<String>) {
        Bridge.nativeNotifyDnsChanged(dns.toSet().joinToString(separator = ","))
    }

    fun notifyTimeZoneChanged(name: String, offset: Int) {
        Bridge.nativeNotifyTimeZoneChanged(name, offset)
    }

    fun notifyInstalledAppsChanged(uids: List<Pair<Int, String>>) {
        val uidList = uids.joinToString(separator = ",") { "${it.first}:${it.second}" }

        Bridge.nativeNotifyInstalledAppChanged(uidList)
    }

    fun startTun(
        fd: Int,
        stack: String,
        gateway: String,
        portal: String,
        dns: String,
        markSocket: (Int) -> Boolean,
        querySocketUid: (protocol: Int, source: InetSocketAddress, target: InetSocketAddress) -> Int
    ) {
        Bridge.nativeStartTun(fd, stack, gateway, portal, dns, object : TunInterface {
            override fun markSocket(fd: Int) {
                markSocket(fd)
            }

            override fun querySocketUid(protocol: Int, source: String, target: String): Int {
                return querySocketUid(
                    protocol,
                    parseInetSocketAddress(source),
                    parseInetSocketAddress(target)
                )
            }
        })
    }

    fun stopTun() {
        Bridge.nativeStopTun()
    }

    fun startHttp(listenAt: String): String? {
        return Bridge.nativeStartHttp(listenAt)
    }

    fun stopHttp() {
        Bridge.nativeStopHttp()
    }

    fun queryGroupNames(excludeNotSelectable: Boolean): List<String> {
        val names = Json.Default.decodeFromString(
            JsonArray.serializer(),
            Bridge.nativeQueryGroupNames(excludeNotSelectable)
        )

        return names.map {
            require(it.jsonPrimitive.isString)

            it.jsonPrimitive.content
        }
    }

    fun queryGroup(name: String, sort: ProxySort): ProxyGroup {
        return Bridge.nativeQueryGroup(name, sort.name)
            ?.let { Json.Default.decodeFromString(ProxyGroup.serializer(), it) }
            ?: ProxyGroup("Unknown", emptyList(), "")
    }

    fun healthCheck(name: String): CompletableDeferred<Unit> {
        return CompletableDeferred<Unit>().apply {
            Bridge.nativeHealthCheck(this, name)
        }
    }

    fun healthCheckAll() {
        Bridge.nativeHealthCheckAll()
    }

    /**
     * 离线查询指定配置目录中的代理分组名列表（不启动服务，不修改 tunnel 状态）。
     */
    fun queryOfflineGroupNames(
        profilePath: File,
        excludeNotSelectable: Boolean,
        ageSecretKey: String? = null
    ): List<String> {
        val raw = Bridge.nativeQueryOfflineGroupNames(
            profilePath.absolutePath,
            excludeNotSelectable,
            ageSecretKey
        ) ?: return emptyList()

        val names = Json.Default.decodeFromString(JsonArray.serializer(), raw)

        return names.map {
            require(it.jsonPrimitive.isString)

            it.jsonPrimitive.content
        }
    }

    /**
     * 离线查询指定代理分组的节点详情与缓存延迟（不启动服务，不修改 tunnel 状态）。
     */
    fun queryOfflineGroup(
        profilePath: File,
        name: String,
        sort: ProxySort,
        ageSecretKey: String? = null
    ): ProxyGroup {
        return Bridge.nativeQueryOfflineGroup(
            profilePath.absolutePath,
            name,
            sort.name,
            ageSecretKey
        )?.let { Json.Default.decodeFromString(ProxyGroup.serializer(), it) }
            ?: ProxyGroup("Unknown", emptyList(), "")
    }

    /**
     * 离线对指定代理分组内的实际代理节点发起直连 URLTest 测速，结果写入进程内缓存。
     */
    fun offlineHealthCheck(
        profilePath: File,
        name: String,
        ageSecretKey: String? = null
    ): CompletableDeferred<Unit> {
        return CompletableDeferred<Unit>().apply {
            Bridge.nativeOfflineHealthCheck(
                this,
                profilePath.absolutePath,
                name,
                ageSecretKey
            )
        }
    }

    fun patchSelector(selector: String, name: String): Boolean {
        return Bridge.nativePatchSelector(selector, name)
    }

    /**
     * 取消指定策略组的手动固定节点，使其恢复自动选择状态。
     */
    fun clearSelector(group: String): Boolean {
        return Bridge.nativeClearSelector(group)
    }

    fun fetchAndValid(
        path: File,
        url: String,
        force: Boolean,
        reportStatus: (FetchStatus) -> Unit
    ): CompletableDeferred<Unit> {
        return CompletableDeferred<Unit>().apply {
            Bridge.nativeFetchAndValid(
                object : FetchCallback {
                    override fun report(statusJson: String) {
                        reportStatus(
                            Json.Default.decodeFromString(
                                FetchStatus.serializer(),
                                statusJson
                            )
                        )
                    }

                    override fun complete(error: String?) {
                        if (error != null)
                            completeExceptionally(ClashException(error))
                        else
                            complete(Unit)
                    }
                },
                path.absolutePath,
                url,
                force
            )
        }
    }

    fun load(path: File): CompletableDeferred<Unit> {
        return CompletableDeferred<Unit>().apply {
            Bridge.nativeLoad(this, path.absolutePath)
        }
    }

    fun queryProviders(): List<Provider> {
        val providers =
            Json.Default.decodeFromString(JsonArray.serializer(), Bridge.nativeQueryProviders())

        return List(providers.size) {
            Json.Default.decodeFromJsonElement(Provider.serializer(), providers[it])
        }
    }

    fun updateProvider(type: Provider.Type, name: String): CompletableDeferred<Unit> {
        return CompletableDeferred<Unit>().apply {
            Bridge.nativeUpdateProvider(this, type.toString(), name)
        }
    }

    fun queryOverride(slot: OverrideSlot): ConfigurationOverride {
        return try {
            ConfigurationOverrideJson.decodeFromString(
                ConfigurationOverride.serializer(),
                Bridge.nativeReadOverride(slot.ordinal)
            )
        } catch (e: Exception) {
            ConfigurationOverride()
        }
    }

    fun patchOverride(slot: OverrideSlot, configuration: ConfigurationOverride) {
        Bridge.nativeWriteOverride(
            slot.ordinal,
            ConfigurationOverrideJson.encodeToString(
                ConfigurationOverride.serializer(),
                configuration
            )
        )
    }

    fun clearOverride(slot: OverrideSlot) {
        Bridge.nativeClearOverride(slot.ordinal)
    }

    fun queryConfiguration(): UiConfiguration {
        return Json.Default.decodeFromString(
            UiConfiguration.serializer(),
            Bridge.nativeQueryConfiguration()
        )
    }

    fun subscribeLogcat(): ReceiveChannel<LogMessage> {
        return Channel<LogMessage>(32).apply {
            Bridge.nativeSubscribeLogcat(object : LogcatInterface {
                override fun received(jsonPayload: String): Boolean {
                    // 通道已关闭时直接返回 false，让 Go 侧取消订阅、释放 JNI GlobalRef 并退出 goroutine
                    if (isClosedForSend) {
                        return false
                    }

                    val message = Json.decodeFromString(LogMessage.serializer(), jsonPayload)
                    val result = trySend(message)
                    // 仅在通道已关闭时停止订阅；缓冲区瞬时满载（isFailure && !isClosed）保持订阅存活
                    return !result.isClosed
                }
            })
        }
    }

    /**
     * 发起流媒体与 AI 平台解锁检测。
     * proxyName 为空时走当前运行模式和分流规则；serviceIds 为空时检测全部默认平台。
     */
    fun checkMediaUnlock(
        taskId: String,
        proxyName: String?,
        serviceIds: List<String>,
        onItem: (UnlockItem) -> Unit
    ): CompletableDeferred<Unit> {
        val joinedServiceIds = serviceIds
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeIf { it.isNotEmpty() }
            ?.joinToString(separator = ",")

        return CompletableDeferred<Unit>().apply {
            Bridge.nativeCheckMediaUnlock(
                object : UnlockCheckCallback {
                    override fun report(itemJson: String) {
                        val item = try {
                            UnlockJson.decodeFromString(UnlockItem.serializer(), itemJson)
                        } catch (e: Exception) {
                            Log.w("Decode unlock item failed: $itemJson", e)
                            return
                        }

                        try {
                            onItem(item)
                        } catch (e: Exception) {
                            Log.w("Dispatch unlock item callback failed", e)
                        }
                    }

                    override fun complete(error: String?) {
                        if (error != null) {
                            completeExceptionally(ClashException(error))
                        } else {
                            complete(Unit)
                        }
                    }
                },
                taskId,
                proxyName,
                joinedServiceIds
            )
        }
    }

    /**
     * 按任务 ID 主动中止正在进行的流媒体解锁检测。
     */
    fun cancelMediaUnlock(taskId: String) {
        Bridge.nativeCancelMediaUnlock(taskId)
    }

    fun setAgeSecretKey(key: String?) {
        Bridge.nativeSetAgeSecretKey(key)
    }

    fun genX25519KeyPair(): AgeKeyPair {
        return parseAgeKeyPair(checkNotNull(Bridge.nativeGenX25519KeyPair()))
    }

    fun genHybridKeyPair(): AgeKeyPair {
        return parseAgeKeyPair(checkNotNull(Bridge.nativeGenHybridKeyPair()))
    }

    fun veritySecretKeys(vararg secretKeys: String): Boolean {
        return Bridge.nativeVeritySecretKeys(secretKeys.firstOrNull() ?: "")
    }

    fun toPublicKeys(vararg secretKeys: String): List<String> {
        return Bridge.nativeToPublicKeys(secretKeys.firstOrNull() ?: "")
            ?.let { Json.Default.decodeFromString(ListSerializer(String.serializer()), it) }
            ?: emptyList()
    }

    fun verityPublicKeys(vararg publicKeys: String): Boolean {
        return Bridge.nativeVerityPublicKeys(publicKeys.firstOrNull() ?: "")
    }

    private fun parseAgeKeyPair(value: String): AgeKeyPair {
        return Json.Default.decodeFromString(AgeKeyPair.serializer(), value)
    }
}