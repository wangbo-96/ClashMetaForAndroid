package com.github.kr328.clash.design.util

import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import java.util.concurrent.CopyOnWriteArraySet

/**
 * 全局外观管理器：负责深浅色主题判定与跨页面外观变更广播。
 */
object AppBackgroundManager {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    /**
     * 依据用户暗黑模式配置与系统当前配置，判断页面实际应渲染为浅色还是暗黑风格。
     */
    fun isNightTheme(context: Context, uiStore: UiStore = UiStore(context)): Boolean {
        return when (uiStore.darkMode) {
            DarkMode.Auto -> {
                (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }

            DarkMode.ForceLight -> false
            DarkMode.ForceDark -> true
        }
    }

    /**
     * 注册全局外观变化监听，用于所有已打开页面即时刷新。
     */
    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    /**
     * 注销全局外观变化监听，避免内存泄漏。
     */
    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /**
     * 仅通知外观相关配置变化（例如深浅色模式或玻璃渲染档位切换）。
     */
    fun notifyAppearanceChanged() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it() }
        } else {
            mainHandler.post {
                listeners.forEach { it() }
            }
        }
    }
}
