package com.github.kr328.clash.util

import androidx.activity.result.contract.ActivityResultContracts
import com.github.kr328.clash.BaseActivity
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.databinding.DialogFetchStatusBinding
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.toBytesString
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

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
     * 展示新版本详情对话框（版本号、包大小、更新日志及 3 个操作按钮）。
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

        suspendCancellableCoroutine { continuation ->
            var settled = false
            fun finishWith(action: UpdatePromptAction) {
                if (settled) return
                settled = true
                if (continuation.isActive) {
                    continuation.resume(action)
                }
            }

            val dialog = MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(DesignR.string.update_available_title, info.versionName))
                .setMessage(messageBuilder.toString())
                .setPositiveButton(DesignR.string.update_now) { _, _ ->
                    finishWith(UpdatePromptAction.UpdateNow)
                }
                .setNegativeButton(DesignR.string.update_later) { _, _ ->
                    finishWith(UpdatePromptAction.Later)
                }
                .setNeutralButton(DesignR.string.update_ignore_version) { _, _ ->
                    finishWith(UpdatePromptAction.IgnoreVersion)
                }
                .setOnCancelListener {
                    finishWith(UpdatePromptAction.Later)
                }
                .create()

            continuation.invokeOnCancellation {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }

            dialog.show()
        }
    }

    /**
     * 展示带进度条和取消按钮的下载对话框，在后台下载并校验 APK。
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

        val progressBinding = DialogFetchStatusBinding.inflate(activity.layoutInflater)
        progressBinding.progressIndicator.isIndeterminate = true
        progressBinding.text.text = activity.getString(
            DesignR.string.update_downloading_progress_unknown,
            0L.toBytesString()
        )

        var userCancelled = false
        var downloadJob: kotlinx.coroutines.Job? = null

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(DesignR.string.update_downloading_title)
            .setView(progressBinding.root)
            .setCancelable(false)
            .setNegativeButton(DesignR.string.cancel) { _, _ ->
                userCancelled = true
                downloadJob?.cancel()
            }
            .create()

        dialog.show()

        try {
            var downloadedFile: File? = null
            var failure: Exception? = null

            val job = activity.launch {
                try {
                    downloadedFile = AppUpdater.downloadAndVerifyApk(
                        context = activity,
                        info = info,
                    ) { progress ->
                        activity.runOnUiThread {
                            if (!dialog.isShowing) {
                                return@runOnUiThread
                            }
                            if (progress.totalBytes > 0L) {
                                val percent = ((progress.downloadedBytes * 100L) / progress.totalBytes)
                                    .toInt()
                                    .coerceIn(0, 100)
                                progressBinding.progressIndicator.isIndeterminate = false
                                progressBinding.progressIndicator.max = 100
                                progressBinding.progressIndicator.setProgressCompat(percent, true)
                                if (percent >= 100) {
                                    progressBinding.text.text = activity.getString(DesignR.string.update_verifying)
                                } else {
                                    progressBinding.text.text = activity.getString(
                                        DesignR.string.update_downloading_progress,
                                        progress.downloadedBytes.toBytesString(),
                                        progress.totalBytes.toBytesString(),
                                        percent
                                    )
                                }
                            } else {
                                progressBinding.progressIndicator.isIndeterminate = true
                                progressBinding.text.text = activity.getString(
                                    DesignR.string.update_downloading_progress_unknown,
                                    progress.downloadedBytes.toBytesString()
                                )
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

            if (userCancelled) {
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
        } finally {
            downloadJob?.cancel()
            if (dialog.isShowing) {
                dialog.dismiss()
            }
        }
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

        suspendCancellableCoroutine { continuation ->
            var settled = false
            fun finishWith(confirmed: Boolean) {
                if (settled) return
                settled = true
                if (continuation.isActive) {
                    continuation.resume(confirmed)
                }
            }

            val dialog = MaterialAlertDialogBuilder(activity)
                .setTitle(DesignR.string.update_install_permission_title)
                .setMessage(DesignR.string.update_install_permission_message)
                .setPositiveButton(DesignR.string.update_go_settings) { _, _ ->
                    finishWith(true)
                }
                .setNegativeButton(DesignR.string.cancel) { _, _ ->
                    finishWith(false)
                }
                .setOnCancelListener {
                    finishWith(false)
                }
                .create()

            continuation.invokeOnCancellation {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }

            dialog.show()
        }
    }
}
