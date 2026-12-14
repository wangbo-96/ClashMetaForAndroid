package com.github.kr328.clash

import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.core.bridge.Bridge
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.SettingsDesign
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.util.AppUpdateFlow
import com.github.kr328.clash.util.AppUpdater
import com.github.kr328.clash.util.UpdateCheckResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

class SettingsActivity : BaseActivity<SettingsDesign>() {
    override val usesFrostedTextBackdrop: Boolean = false

    override fun onGlobalBackgroundUpdated() {
        design?.refreshBackgroundStyle(uiStore)
        design?.refreshSummary(uiStore, uiStore.enableVpn)
    }

    private var checkingUpdate: Boolean = false

    override suspend fun main() {
        val design = SettingsDesign(this)

        setContentDesign(design)
        design.setAppVersion(queryAppShortVersionName())
        design.refreshSummary(uiStore, uiStore.enableVpn)

        while (isActive) {
            select<Unit> {
                events.onReceive { event ->
                    if (event == Event.ActivityStart) {
                        design.refreshSummary(uiStore, uiStore.enableVpn)
                    }
                }
                design.requests.onReceive {
                    when (it) {
                        SettingsDesign.Request.StartBackground ->
                            startActivity(BackgroundSettingsActivity::class.intent)
                        SettingsDesign.Request.StartApp ->
                            startActivity(AppSettingsActivity::class.intent)
                        SettingsDesign.Request.StartNetwork ->
                            startActivity(NetworkSettingsActivity::class.intent)
                        SettingsDesign.Request.StartOverride ->
                            startActivity(OverrideSettingsActivity::class.intent)
                        SettingsDesign.Request.StartMetaFeature ->
                            startActivity(MetaFeatureSettingsActivity::class.intent)
                        SettingsDesign.Request.StartHelp ->
                            startActivity(HelpActivity::class.intent)
                        SettingsDesign.Request.CheckUpdate -> {
                            launch {
                                checkUpdateManually(design)
                            }
                        }
                        SettingsDesign.Request.StartAbout ->
                            design.showAbout(queryAppVersionName())
                    }
                }
            }
        }
    }

    /**
     * 在独立设置页内执行手动检查更新与下载安装流程。
     */
    private suspend fun checkUpdateManually(design: SettingsDesign) {
        if (checkingUpdate) {
            design.showToast(DesignR.string.check_update_checking, ToastDuration.Short)
            return
        }

        checkingUpdate = true
        try {
            design.setUpdateSummary(getString(DesignR.string.check_update_checking))

            val result = AppUpdater.checkForUpdate()
            uiStore.lastUpdateCheckTime = System.currentTimeMillis()

            when (result) {
                is UpdateCheckResult.NewVersion -> {
                    design.setUpdateSummary(
                        getString(DesignR.string.check_update_new_version_subtext, result.info.versionName)
                    )
                    AppUpdateFlow.promptAndInstallUpdate(
                        activity = this,
                        uiStore = uiStore,
                        info = result.info,
                    ) { message ->
                        design.showToast(message, ToastDuration.Long)
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    design.setUpdateSummary(getString(DesignR.string.check_update_up_to_date))
                    design.showToast(DesignR.string.check_update_up_to_date, ToastDuration.Short)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Check app update failed in SettingsActivity", e)
            design.setUpdateSummary(getString(DesignR.string.check_update_summary_idle))
            design.showToast(DesignR.string.check_update_failed, ToastDuration.Long)
        } finally {
            checkingUpdate = false
        }
    }

    private suspend fun queryAppShortVersionName(): String {
        return withContext(Dispatchers.IO) {
            packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        }
    }

    private suspend fun queryAppVersionName(): String {
        return withContext(Dispatchers.IO) {
            packageManager.getPackageInfo(packageName, 0).versionName + "\n" + Bridge.nativeCoreVersion().replace("_", "-")
        }
    }
}
