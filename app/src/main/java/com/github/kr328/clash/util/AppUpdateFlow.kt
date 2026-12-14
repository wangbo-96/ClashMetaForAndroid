package com.github.kr328.clash.util

import androidx.activity.result.contract.ActivityResultContracts
import com.github.kr328.clash.BaseActivity
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.dialog.withLiquidProgressDialog
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.toBytesString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 承载发现新版本后的用户选择结果。
 */
private enum class UpdatePromptAction {
    UpdateNow,
    Later,
    IgnoreVersion,
}

/**
 * 复用在 MainActivity 与 SettingsActivity 的应用更新交互流程：
 * 展示新版本详情 -> 带实时进度条下载并校验 -> 引导安装未知应用权限 -> 拉起系统安装器。
 */
object AppUpdateFlow {
    /**
     * 弹出新版本提示对话框，并在用户确认后完成下载、校验与安装流程。
     */
    suspend fun promptAndInstallUpdate(
        activity: BaseActivity<*>,
        uiStore: UiStore,
        info: AppUpdateInfo,
        showMessage: suspend (String) -> Unit,
    ) {
        val action = showUpdateAvailableDialog(activity, info)
        when (action) {
            UpdatePromptAction.IgnoreVersion -> {
                uiStore.ignoredUpdateVersionCode = info.versionCode
                return
            }
            UpdatePromptAction.Later -> {
                return
            }
            UpdatePromptAction.UpdateNow -> Unit
        }

        // 用户主动点更新后，清除旧的忽略标记
        if (uiStore.ignoredUpdateVersionCode == info.versionCode) {
            uiStore.ignoredUpdateVersionCode = 0
        }

        val downloadedApk = downloadWithProgressDialog(activity, info, showMessage) ?: return
        installApkWithPermissionGuide(activity, downloadedApk, showMessage)
    }

    /**
     * 展示新版本详情液态玻璃对话框（版本号、包大小、更新日志及 3 个操作按钮）。
     */
    private suspend fun showUpdateAvailableDialog(
        activity: BaseActivity<*>,
        info: AppUpdateInfo,
    ): UpdatePromptAction = withContext(Dispatchers.Main) {
        if (activity.isFinishing || activity.isDestroyed) {
            return@withContext UpdatePromptAction.Later
        }

        val messageBuilder = StringBuilder()
        if (info.apkSize > 0L) {
            messageBuilder.append(
                activity.getString(DesignR.string.update_package_size, info.apkSize.toBytesString())
            )
            messageBuilder.append("\n\n")
        }

        val notes = info.releaseNotes.ifBlank {
            activity.getString(DesignR.string.update_no_release_notes)
        }
        messageBuilder.append(notes)

        when (
            activity.showLiquidAlertDialog(
                title = activity.getString(DesignR.string.update_available_title, info.versionName),
                message = messageBuilder.toString(),
                positiveText = activity.getString(DesignR.string.update_now),
                negativeText = activity.getString(DesignR.string.update_later),
                neutralText = activity.getString(DesignR.string.update_ignore_version),
                cancelable = true,
            )
        ) {
            AlertDialogAction.Positive -> UpdatePromptAction.UpdateNow
            AlertDialogAction.Neutral -> UpdatePromptAction.IgnoreVersion
            AlertDialogAction.Negative, AlertDialogAction.Dismissed -> UpdatePromptAction.Later
        }
    }

    /**
     * 展示带进度条和取消按钮的液态玻璃下载对话框，在后台下载并校验 APK。
     * 用户取消或失败时返回 null。
     */
    private suspend fun downloadWithProgressDialog(
        activity: BaseActivity<*>,
        info: AppUpdateInfo,
        showMessage: suspend (String) -> Unit,
    ): File? = withContext(Dispatchers.Main) {
        if (activity.isFinishing || activity.isDestroyed) {
            return@withContext null
        }

        val userCancelled = AtomicBoolean(false)
        var downloadJob: Job? = null
        var downloadedFile: File? = null
        var failure: Exception? = null

        activity.withLiquidProgressDialog(
            title = activity.getString(DesignR.string.update_downloading_title),
            cancelText = activity.getString(DesignR.string.cancel),
            onCancel = {
                userCancelled.set(true)
                downloadJob?.cancel()
            },
        ) {
            configure {
                isIndeterminate = true
                text = activity.getString(
                    DesignR.string.update_downloading_progress_unknown,
                    0L.toBytesString()
                )
            }

            coroutineScope {
                val uiUpdateScope = this
                val job = launch {
                    try {
                        downloadedFile = AppUpdater.downloadAndVerifyApk(
                            context = activity,
                            info = info,
                        ) { progress ->
                            if (userCancelled.get()) return@downloadAndVerifyApk
                            uiUpdateScope.launch(Dispatchers.Main.immediate) {
                                if (userCancelled.get()) return@launch
                                configure {
                                    if (progress.totalBytes > 0L) {
                                        val percent = ((progress.downloadedBytes * 100L) / progress.totalBytes)
                                            .toInt()
                                            .coerceIn(0, 100)
                                        isIndeterminate = false
                                        max = 100
                                        this.progress = percent
                                        text = if (percent >= 100) {
                                            activity.getString(DesignR.string.update_verifying)
                                        } else {
                                            activity.getString(
                                                DesignR.string.update_downloading_progress,
                                                progress.downloadedBytes.toBytesString(),
                                                progress.totalBytes.toBytesString(),
                                                percent
                                            )
                                        }
                                    } else {
                                        isIndeterminate = true
                                        text = activity.getString(
                                            DesignR.string.update_downloading_progress_unknown,
                                            progress.downloadedBytes.toBytesString()
                                        )
                                    }
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failure = e
                    }
                }
                downloadJob = job
                job.join()
            }
        }

        if (userCancelled.get()) {
            return@withContext null
        }

        val error = failure
        if (error != null) {
            Log.w("Download update APK failed", error)
            val message = if (error is UpdateVerificationException) {
                activity.getString(DesignR.string.update_verify_failed)
            } else {
                activity.getString(
                    DesignR.string.update_download_failed,
                    error.message ?: activity.getString(DesignR.string.error)
                )
            }
            showMessage(message)
            return@withContext null
        }

        return@withContext downloadedFile
    }

    /**
     * 检查并引导“允许安装未知应用”权限，权限就绪后拉起系统安装器。
     */
    private suspend fun installApkWithPermissionGuide(
        activity: BaseActivity<*>,
        apkFile: File,
        showMessage: suspend (String) -> Unit,
    ) {
        if (!AppUpdater.canInstallPackages(activity)) {
            val shouldOpenSettings = showInstallPermissionDialog(activity)
            if (!shouldOpenSettings) {
                return
            }

            try {
                activity.startActivityForResult(
                    ActivityResultContracts.StartActivityForResult(),
                    AppUpdater.createUnknownSourcesSettingsIntent(activity)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Open unknown sources settings failed", e)
                showMessage(activity.getString(DesignR.string.update_install_permission_denied))
                return
            }

            if (!AppUpdater.canInstallPackages(activity)) {
                showMessage(activity.getString(DesignR.string.update_install_permission_denied))
                return
            }
        }

        try {
            val installIntent = AppUpdater.createInstallApkIntent(activity, apkFile)
            activity.startActivity(installIntent)
        } catch (e: Exception) {
            Log.w("Start APK installer failed", e)
            showMessage(
                activity.getString(
                    DesignR.string.update_download_failed,
                    e.message ?: activity.getString(DesignR.string.error)
                )
            )
        }
    }

    /**
     * 弹窗提示用户前往系统设置开启“允许安装未知应用”权限。
     */
    private suspend fun showInstallPermissionDialog(
        activity: BaseActivity<*>,
    ): Boolean = withContext(Dispatchers.Main) {
        if (activity.isFinishing || activity.isDestroyed) {
            return@withContext false
        }

        activity.showLiquidAlertDialog(
            title = activity.getString(DesignR.string.update_install_permission_title),
            message = activity.getString(DesignR.string.update_install_permission_message),
            positiveText = activity.getString(DesignR.string.update_go_settings),
            negativeText = activity.getString(DesignR.string.cancel),
            cancelable = true,
        ) == AlertDialogAction.Positive
    }
}
