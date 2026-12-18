package com.github.kr328.clash.service.clash.module

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.github.kr328.clash.common.compat.getColorCompat
import com.github.kr328.clash.common.compat.pendingIntentFlags
import com.github.kr328.clash.common.compat.startForegroundCompat
import com.github.kr328.clash.common.constants.Components
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.service.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select

class StaticNotificationModule(service: Service) : Module<Unit>(service) {
    private val initialLoadVersion = ConfigurationModule.loadVersion

    private val builder = NotificationCompat.Builder(service, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_logo_service)
        .setOngoing(true)
        .setColor(service.getColorCompat(R.color.color_clash))
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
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

    override suspend fun run() {
        var hasProfileLoaded = false
        var lastTitle: String? = null

        val profileLoaded = receiveBroadcast(capacity = Channel.CONFLATED) {
            addAction(Intents.ACTION_PROFILE_LOADED)
        }

        val proxyChanged = receiveBroadcast(capacity = Channel.CONFLATED) {
            addAction(Intents.ACTION_PROXY_CHANGED)
            addAction(Intents.ACTION_TUNNEL_MODE_CHANGED)
        }

        val screenOn = receiveBroadcast(false, Channel.CONFLATED) {
            addAction(Intent.ACTION_SCREEN_ON)
        }

        fun updateNotification(force: Boolean) {
            // 配置重载并恢复持久化节点期间跳过本次刷新，待加载完成广播后再统一更新
            if (ConfigurationModule.isRestoringSelections) {
                return
            }

            val title = resolveNotificationTitleInfo(service).combinedTitle
            if (!force && title == lastTitle) {
                return
            }

            lastTitle = title

            val notification = builder
                .setContentTitle(title)
                .setContentText(service.getText(R.string.running))
                .build()

            service.startForegroundCompat(R.id.nf_clash_status, notification)
        }

        // 若配置在广播注册完成前极短时间内已加载完毕，直接补刷一次，防止通知卡在“载入中”
        if (ConfigurationModule.loadVersion != initialLoadVersion) {
            hasProfileLoaded = true
            updateNotification(force = true)
        }

        while (true) {
            select<Unit> {
                profileLoaded.onReceive {
                    hasProfileLoaded = true
                    updateNotification(force = true)
                }
                proxyChanged.onReceive {
                    if (hasProfileLoaded) {
                        updateNotification(force = false)
                    }
                }
                screenOn.onReceive {
                    // 静态模式不启用后台定时器，仅在亮屏时检查自动策略组是否已切换节点
                    if (hasProfileLoaded) {
                        updateNotification(force = false)
                    }
                }
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "clash_status_channel"

        fun createNotificationChannel(service: Service) {
            NotificationManagerCompat.from(service).createNotificationChannel(
                NotificationChannelCompat.Builder(
                    CHANNEL_ID,
                    NotificationManagerCompat.IMPORTANCE_LOW
                ).setName(service.getText(R.string.clash_service_status_channel)).build()
            )
        }

        fun notifyLoadingNotification(service: Service) {
            val notification =
                NotificationCompat.Builder(service, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_logo_service)
                    .setOngoing(true)
                    .setColor(service.getColorCompat(R.color.color_clash))
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setContentTitle(service.getText(R.string.loading))
                    .build()

            service.startForegroundCompat(R.id.nf_clash_status, notification)
        }
    }
}
