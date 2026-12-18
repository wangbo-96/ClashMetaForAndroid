package com.github.kr328.clash.service.clash.module

import android.app.Service
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.service.StatusProvider
import com.github.kr328.clash.service.data.ImportedDao
import com.github.kr328.clash.service.data.SelectionDao
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.service.util.importedDir
import com.github.kr328.clash.service.util.sendProfileLoaded
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select
import java.util.*

class ConfigurationModule(service: Service) : Module<ConfigurationModule.LoadException>(service) {
    data class LoadException(val message: String)

    private val store = ServiceStore(service)
    private val reload = Channel<Unit>(Channel.CONFLATED)

    override suspend fun run() {
        val broadcasts = receiveBroadcast {
            addAction(Intents.ACTION_PROFILE_CHANGED)
            addAction(Intents.ACTION_OVERRIDE_CHANGED)
        }

        var loaded: UUID? = null

        reload.trySend(Unit)

        while (true) {
            val changed: UUID? = select {
                broadcasts.onReceive {
                    if (it.action == Intents.ACTION_PROFILE_CHANGED)
                        UUID.fromString(it.getStringExtra(Intents.EXTRA_UUID))
                    else
                        null
                }
                reload.onReceive {
                    null
                }
            }

            try {
                val current = store.activeProfile
                    ?: throw NullPointerException("No profile selected")

                if (current == loaded && changed != null && changed != loaded)
                    continue

                loaded = current

                val active = ImportedDao().queryByUUID(current)
                    ?: throw NullPointerException("No profile selected")

                isRestoringSelections = true
                try {
                    Clash.setAgeSecretKey(active.ageSecretKey?.takeIf { it.isNotBlank() })

                    Clash.load(service.importedDir.resolve(active.uuid.toString())).await()

                    // 恢复各策略组的持久化选择；若分组/节点已失效（含不可选分组），patchSelector 会返回 false 并自动清理
                    val remove = SelectionDao().querySelections(active.uuid)
                        .filterNot { Clash.patchSelector(it.proxy, it.selected) }
                        .map { it.proxy }

                    if (remove.isNotEmpty()) {
                        SelectionDao().removeSelections(active.uuid, remove)
                    }
                } finally {
                    isRestoringSelections = false
                }

                StatusProvider.currentProfile = active.name
                loadVersion += 1L

                service.sendProfileLoaded(current)

                Log.d("Profile ${active.name} loaded")
            } catch (e: Exception) {
                return enqueueEvent(LoadException(redactSensitiveText(e.message ?: "Unknown")))
            }
        }
    }

    companion object {
        // 标记正在加载配置并恢复持久化节点选择，期间禁止外部查询误清理尚未恢复的 Fallback 记录
        @Volatile
        var isRestoringSelections: Boolean = false

        // 每次配置成功加载并恢复节点选择后递增，供通知模块兜底检测启动阶段是否已完成加载
        @Volatile
        var loadVersion: Long = 0L
    }
}
