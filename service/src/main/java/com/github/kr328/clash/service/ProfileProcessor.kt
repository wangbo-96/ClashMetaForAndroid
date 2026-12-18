package com.github.kr328.clash.service

import android.content.Context
import android.net.Uri
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.bridge.ClashException
import com.github.kr328.clash.core.model.FetchStatus
import com.github.kr328.clash.service.data.Imported
import com.github.kr328.clash.service.data.ImportedDao
import com.github.kr328.clash.service.data.Pending
import com.github.kr328.clash.service.data.PendingDao
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.service.remote.IFetchObserver
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.service.util.importedDir
import com.github.kr328.clash.service.util.pendingDir
import com.github.kr328.clash.service.util.processingDir
import com.github.kr328.clash.service.util.sendProfileChanged
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.*
import java.util.concurrent.TimeUnit

object ProfileProcessor {
    private val profileLock = Mutex()
    private val processLock = Mutex()

    suspend fun apply(context: Context, uuid: UUID, callback: IFetchObserver? = null) {
        withContext(NonCancellable) {
            processLock.withLock {
                val snapshot = profileLock.withLock {
                    val pending =
                        PendingDao().queryByUUID(uuid) ?: throw IllegalArgumentException("profile $uuid not found")

                    pending.enforceFieldValid()

                    context.processingDir.deleteRecursively()
                    context.processingDir.mkdirs()

                    context.pendingDir.resolve(pending.uuid.toString())
                        .copyRecursively(context.processingDir, overwrite = true)

                    pending
                }

                Clash.setAgeSecretKey(snapshot.ageSecretKey?.takeIf { it.isNotBlank() })

                val force = snapshot.type != Profile.Type.File
                val subscriptionInfo = fetchProfile(context, snapshot.source, force, callback)

                profileLock.withLock {
                    if (PendingDao().queryByUUID(snapshot.uuid) == snapshot) {
                        context.importedDir.resolve(snapshot.uuid.toString()).deleteRecursively()
                        context.processingDir.copyRecursively(context.importedDir.resolve(snapshot.uuid.toString()))

                        val old = ImportedDao().queryByUUID(snapshot.uuid)
                        val resolvedName = resolveImportedName(
                            context,
                            snapshot.name,
                            subscriptionInfo?.subName,
                            old,
                        )
                        val updateInterval = subscriptionInfo?.subUpdateInterval
                            ?.takeIf { old == null && snapshot.interval == 0L }
                            ?: snapshot.interval
                        val useFreshUsage = subscriptionInfo.hasValidSubscriptionUsage()
                        val fallbackFromOld = old != null &&
                            hasValidUsage(old.upload, old.download, old.total, old.expire)
                        val resolvedUpload: Long
                        val resolvedDownload: Long
                        val resolvedTotal: Long
                        val resolvedExpire: Long
                        when {
                            useFreshUsage -> {
                                resolvedUpload = subscriptionInfo?.subUpload ?: 0L
                                resolvedDownload = subscriptionInfo?.subDownload ?: 0L
                                resolvedTotal = subscriptionInfo?.subTotal ?: 0L
                                resolvedExpire = subscriptionInfo?.subExpire ?: 0L
                            }

                            fallbackFromOld -> {
                                // 本地文件编辑、仅改名或服务端本次未返回有效流量头时，保留旧记录统计信息
                                resolvedUpload = old!!.upload
                                resolvedDownload = old.download
                                resolvedTotal = old.total
                                resolvedExpire = old.expire
                            }

                            else -> {
                                // 克隆配置等尚无旧 imported 记录的场景，沿用 pending 快照中的统计信息
                                resolvedUpload = snapshot.upload
                                resolvedDownload = snapshot.download
                                resolvedTotal = snapshot.total
                                resolvedExpire = snapshot.expire
                            }
                        }

                        val new = Imported(
                            snapshot.uuid,
                            resolvedName,
                            snapshot.type,
                            snapshot.source,
                            updateInterval,
                            resolvedUpload,
                            resolvedDownload,
                            resolvedTotal,
                            resolvedExpire,
                            old?.createdAt ?: System.currentTimeMillis(),
                            ageSecretKey = snapshot.ageSecretKey
                        )
                        if (old != null) {
                            ImportedDao().update(new)
                        } else {
                            ImportedDao().insert(new)
                            if (ImportedDao().queryAllUUIDs().singleOrNull() == snapshot.uuid) {
                                ServiceStore(context).activeProfile = snapshot.uuid
                            }
                        }

                        PendingDao().remove(snapshot.uuid)

                        context.pendingDir.resolve(snapshot.uuid.toString()).deleteRecursively()

                        context.sendProfileChanged(snapshot.uuid)
                    }
                }
            }
        }
    }

    suspend fun update(context: Context, uuid: UUID, callback: IFetchObserver?) {
        withContext(NonCancellable) {
            processLock.withLock {
                val snapshot = profileLock.withLock {
                    val imported =
                        ImportedDao().queryByUUID(uuid) ?: throw IllegalArgumentException("profile $uuid not found")

                    context.processingDir.deleteRecursively()
                    context.processingDir.mkdirs()

                    context.importedDir.resolve(imported.uuid.toString())
                        .copyRecursively(context.processingDir, overwrite = true)

                    imported
                }

                Clash.setAgeSecretKey(snapshot.ageSecretKey?.takeIf { it.isNotBlank() })

                val subscriptionInfo = fetchProfile(context, snapshot.source, true, callback)

                profileLock.withLock {
                    val imported = ImportedDao().queryByUUID(snapshot.uuid)
                    if (imported != null) {
                        context.importedDir.resolve(snapshot.uuid.toString()).deleteRecursively()
                        context.processingDir.copyRecursively(context.importedDir.resolve(snapshot.uuid.toString()))

                        if (subscriptionInfo.hasValidSubscriptionUsage()) {
                            ImportedDao().update(
                                imported.copy(
                                    upload = subscriptionInfo?.subUpload ?: 0L,
                                    download = subscriptionInfo?.subDownload ?: 0L,
                                    total = subscriptionInfo?.subTotal ?: 0L,
                                    expire = subscriptionInfo?.subExpire ?: 0L,
                                )
                            )
                        }

                        context.sendProfileChanged(snapshot.uuid)
                    }
                }
            }
        }
    }

    private suspend fun fetchProfile(
        context: Context,
        source: String,
        force: Boolean,
        callback: IFetchObserver?,
    ): FetchStatus? {
        var subscriptionInfo: FetchStatus? = null
        var cb = callback

        try {
            Clash.fetchAndValid(context.processingDir, source, force) {
                if (it.action == FetchStatus.Action.SubscriptionInfo) {
                    subscriptionInfo = it
                    return@fetchAndValid
                }

                try {
                    cb?.updateStatus(it)
                } catch (e: Exception) {
                    cb = null

                    Log.w("Report fetch status: $e", e)
                }
            }.await()
        } catch (e: ClashException) {
            val rawMessage = e.message
            if (rawMessage != null) {
                val safeMessage = redactSensitiveText(rawMessage)
                if (safeMessage != rawMessage) {
                    throw ClashException(safeMessage)
                }
            }
            throw e
        }

        return subscriptionInfo
    }

    suspend fun delete(context: Context, uuid: UUID) {
        withContext(NonCancellable) {
            profileLock.withLock {
                ImportedDao().remove(uuid)
                PendingDao().remove(uuid)

                val pending = context.pendingDir.resolve(uuid.toString())
                val imported = context.importedDir.resolve(uuid.toString())

                pending.deleteRecursively()
                imported.deleteRecursively()

                context.sendProfileChanged(uuid)
            }
        }
    }

    suspend fun release(context: Context, uuid: UUID): Boolean {
        return withContext(NonCancellable) {
            profileLock.withLock {
                PendingDao().remove(uuid)

                context.pendingDir.resolve(uuid.toString()).deleteRecursively()
            }
        }
    }

    suspend fun active(context: Context, uuid: UUID) {
        withContext(NonCancellable) {
            profileLock.withLock {
                if (ImportedDao().exists(uuid)) {
                    val store = ServiceStore(context)

                    store.activeProfile = uuid

                    context.sendProfileChanged(uuid)
                }
            }
        }
    }

    // 仅在首次导入且用户未修改默认名称时，自动填入从订阅中解析出的机场名称
    private fun resolveImportedName(
        context: Context,
        currentName: String,
        subName: String?,
        old: Imported?,
    ): String {
        if (old != null) {
            return currentName
        }

        val extracted = subName?.trim()?.takeIf { it.isNotEmpty() } ?: return currentName
        val defaultNameResId = context.resources.getIdentifier("new_profile", "string", context.packageName)
        val defaultName = if (defaultNameResId != 0) context.getString(defaultNameResId) else null

        return if (currentName.isBlank() || (defaultName != null && currentName == defaultName)) {
            extracted
        } else {
            currentName
        }
    }

    private fun Pending.enforceFieldValid() {
        val scheme = Uri.parse(source)?.scheme?.lowercase(Locale.getDefault())

        when {
            name.isBlank() -> throw IllegalArgumentException("Empty name")

            source.isEmpty() && type != Profile.Type.File -> throw IllegalArgumentException("Invalid url")

            source.isNotEmpty() && scheme != "https" && scheme != "http" && scheme != "content" -> throw IllegalArgumentException(
                "Unsupported url ${redactSensitiveText(source)}"
            )

            interval != 0L && TimeUnit.MILLISECONDS.toMinutes(interval) < 15 -> throw IllegalArgumentException("Invalid interval")
        }
    }

    private fun FetchStatus?.hasValidSubscriptionUsage(): Boolean {
        if (this == null) {
            return false
        }

        return hasValidUsage(
            upload = subUpload ?: 0L,
            download = subDownload ?: 0L,
            total = subTotal ?: 0L,
            expire = subExpire ?: 0L,
        )
    }

    private fun hasValidUsage(upload: Long, download: Long, total: Long, expire: Long): Boolean {
        return upload > 0L || download > 0L || total > 0L || expire > 0L
    }

}
