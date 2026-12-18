package com.github.kr328.clash.service.clash.module

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import com.github.kr328.clash.common.compat.getColorCompat
import com.github.kr328.clash.common.compat.pendingIntentFlags
import com.github.kr328.clash.common.constants.Components
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.util.ticker
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.util.trafficDownload
import com.github.kr328.clash.core.util.trafficUpload
import com.github.kr328.clash.service.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import java.util.concurrent.TimeUnit

class DynamicNotificationModule(service: Service) : Module<Unit>(service) {
    private val initialLoadVersion = ConfigurationModule.loadVersion

    private val builder = NotificationCompat.Builder(service, StaticNotificationModule.CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_logo_service)
        .setOngoing(true)
        .setColor(service.getColorCompat(R.color.color_clash))
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setContentTitle(service.getString(R.string.notification_not_selected))
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(
            PendingIntent.getActivity(
                service,
                R.id.nf_clash_status,
                Intent().setComponent(Components.MAIN_ACTIVITY)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                pendingIntentFlags(PendingIntent.FLAG_UPDATE_CURRENT)
            )
        )

    private val notificationManager = NotificationManagerCompat.from(service)

    private var titleInfo = NotificationTitleInfo(
        profileName = service.getString(R.string.notification_not_selected),
        nodeLabel = null,
    )

    private fun update() {
        val now = Clash.queryTrafficNow()
        val total = Clash.queryTrafficTotal()

        val uploading = now.trafficUpload()
        val downloading = now.trafficDownload()
        val uploaded = total.trafficUpload()
        val downloaded = total.trafficDownload()

        val speedText = service.getString(
            R.string.clash_notification_content,
            "$uploading/s", "$downloading/s"
        )
        val totalText = service.getString(
            R.string.clash_notification_content,
            uploaded, downloaded
        )
        // Android 12+ 折叠态会把 contentTitle 与 subText 拼在同一行；
        // 有节点名时折叠态标题仅放节点名、第二行在网速后放配置名；无节点名时回退为标题放配置名、第二行仅放网速。
        val nodeLabel = titleInfo.nodeLabel?.takeIf { it.isNotBlank() }
        val collapsedTitle = nodeLabel ?: titleInfo.profileName
        val collapsedContentText = if (nodeLabel == null) {
            speedText
        } else {
            "$speedText · ${titleInfo.profileName}"
        }

        val notification = builder
            .setContentTitle(collapsedTitle)
            .setContentText(collapsedContentText)
            .setSubText(totalText)
            .setStyle(
                // 展开态 subText 位于顶栏应用名旁，标题行紧凑展示「节点名 · 配置名」
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(titleInfo.combinedTitle)
                    .bigText(speedText)
            )
            .build()

        notificationManager.notify(R.id.nf_clash_status, notification)
    }

    override suspend fun run() = coroutineScope {
        var shouldUpdate = service.getSystemService<PowerManager>()?.isInteractive ?: true
        var hasProfileLoaded = false
        var lastNodeRefreshAtMs = 0L

        val screenToggle = receiveBroadcast(false, Channel.CONFLATED) {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }

        // 配置加载与节点变更分开监听，避免合并通道时节点变更覆盖掉首次配置加载事件
        val profileLoaded = receiveBroadcast(capacity = Channel.CONFLATED) {
            addAction(Intents.ACTION_PROFILE_LOADED)
        }

        val proxyChanged = receiveBroadcast(capacity = Channel.CONFLATED) {
            addAction(Intents.ACTION_PROXY_CHANGED)
            addAction(Intents.ACTION_TUNNEL_MODE_CHANGED)
        }

        val ticker = ticker(TimeUnit.SECONDS.toMillis(1))

        fun refreshTitle() {
            // 配置重载并恢复持久化节点期间保持当前标题，避免短暂闪烁为无节点状态
            if (ConfigurationModule.isRestoringSelections) {
                return
            }

            titleInfo = resolveNotificationTitleInfo(service)
            lastNodeRefreshAtMs = SystemClock.elapsedRealtime()
        }

        // 若配置在广播注册完成前极短时间内已加载完毕，直接补刷一次，防止通知卡在“载入中”
        if (ConfigurationModule.loadVersion != initialLoadVersion) {
            hasProfileLoaded = true
            refreshTitle()
            update()
        }

        while (true) {
            select<Unit> {
                screenToggle.onReceive {
                    when (it.action) {
                        Intent.ACTION_SCREEN_ON -> {
                            shouldUpdate = true
                            // 亮屏时立即重查一次节点，及时同步息屏期间自动策略组可能发生的切换
                            if (hasProfileLoaded) {
                                refreshTitle()
                                update()
                            }
                        }

                        Intent.ACTION_SCREEN_OFF -> {
                            shouldUpdate = false
                        }
                    }
                }
                profileLoaded.onReceive {
                    hasProfileLoaded = true
                    refreshTitle()
                    update()
                }
                proxyChanged.onReceive {
                    if (hasProfileLoaded) {
                        refreshTitle()
                        update()
                    }
                }
                if (shouldUpdate) {
                    ticker.onReceive {
                        // 首份配置加载完成前保留“载入中”通知，避免过早刷新成未选择状态
                        if (!hasProfileLoaded) {
                            return@onReceive
                        }

                        // 亮屏期间按固定周期保底同步一次，覆盖内核后台自动测速或外部控制器切换节点的情况
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastNodeRefreshAtMs >= NODE_REFRESH_INTERVAL_MS) {
                            refreshTitle()
                        }
                        update()
                    }
                }
            }
        }
    }

    companion object {
        private val NODE_REFRESH_INTERVAL_MS = TimeUnit.SECONDS.toMillis(10)
    }
}
