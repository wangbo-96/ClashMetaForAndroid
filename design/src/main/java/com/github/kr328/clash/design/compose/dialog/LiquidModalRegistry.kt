package com.github.kr328.clash.design.compose.dialog

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.github.kr328.clash.design.compose.components.LiquidModalHost
import com.github.kr328.clash.design.compose.components.LiquidModalHostState
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.store.UiStore
import com.kyant.backdrop.backdrops.emptyBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.WeakHashMap

/**
 * 向上解包 `ContextWrapper` 链，安全解析宿主 [Activity]。
 */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

/**
 * 按 [Activity] 维度维护的树内 [LiquidModalHostState] 注册表：
 * 让 `Context.requestModelTextInput`、`Context.withModelProgressBar`、`AppUpdateFlow`
 * 等无 Composable 上下文的挂起调用也能直接把弹窗推入当前页面的 Layer 3 [LiquidModalHost]，
 * 享有实时 `contentBackdrop` 液态玻璃折射；对于 Phase 1–4 期间尚未迁移的传统 XML Activity，
 * 自动通过 [withLiquidModalHost] 回落到透明全屏 `ComponentDialog(ComposeView)`。
 */
object LiquidModalRegistry {
    private val lock = Any()
    private val stacks = WeakHashMap<Activity, ArrayDeque<LiquidModalHostState>>()

    fun register(activity: Activity, hostState: LiquidModalHostState) {
        synchronized(lock) {
            val deque = stacks.getOrPut(activity) { ArrayDeque() }
            deque.remove(hostState)
            deque.addLast(hostState)
        }
    }

    fun unregister(activity: Activity, hostState: LiquidModalHostState) {
        synchronized(lock) {
            val deque = stacks[activity] ?: return
            deque.remove(hostState)
            if (deque.isEmpty()) {
                stacks.remove(activity)
            }
        }
    }

    fun currentFor(context: Context): LiquidModalHostState? {
        val activity = context.findActivity() ?: return null
        synchronized(lock) {
            return stacks[activity]?.lastOrNull()
        }
    }
}

/**
 * 在当前 [Context] 关联的 [LiquidModalHostState] 中执行模态操作：
 * - 若宿主页面已接入 Compose 树（[LiquidModalRegistry.currentFor] 非空），直接在树内 Layer 3 渲染；
 * - 否则在主线程拉起透明全屏 `ComponentDialog(ComposeView)` 承载 [LiquidModalHost]，
 *   并在操作结束或协程取消时自动关闭销毁。
 */
suspend fun <T> Context.withLiquidModalHost(
    block: suspend (LiquidModalHostState) -> T,
): T {
    val registered = LiquidModalRegistry.currentFor(this)
    if (registered != null) {
        return withContext(Dispatchers.Main.immediate) {
            block(registered)
        }
    }

    return withContext(Dispatchers.Main.immediate) {
        val activity = findActivity()
        val hostState = LiquidModalHostState()
        val dialog = ComponentDialog(this@withLiquidModalHost, android.R.style.Theme_Translucent_NoTitleBar).apply {
            setCancelable(false)
            setCanceledOnTouchOutside(false)
            window?.apply {
                WindowCompat.setDecorFitsSystemWindows(this, false)
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                @Suppress("DEPRECATION")
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }

        val composeView = ComposeView(this@withLiquidModalHost).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val uiStore = remember { UiStore(this@withLiquidModalHost) }
                ClashLiquidTheme(uiStore = uiStore) {
                    CompositionLocalProvider(LocalLiquidModalHostState provides hostState) {
                        LiquidModalHost(
                            hostState = hostState,
                            backdrop = emptyBackdrop(),
                        )
                    }
                }
            }
        }

        dialog.setContentView(composeView)
        dialog.window?.decorView?.let { decorView ->
            decorView.setViewTreeLifecycleOwner(dialog)
            decorView.setViewTreeSavedStateRegistryOwner(dialog)
            decorView.setViewTreeOnBackPressedDispatcherOwner(dialog)
            (activity as? ViewModelStoreOwner)?.let { owner ->
                decorView.setViewTreeViewModelStoreOwner(owner)
            }
        }

        if (activity != null) {
            LiquidModalRegistry.register(activity, hostState)
        }
        dialog.show()
        // 在 dialog.show() 完成 Window 初始化之后再锁定全屏铺满与透明系统栏，防止 Dialog.onCreate 重置为 WRAP_CONTENT
        dialog.window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            @Suppress("DEPRECATION")
            statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            navigationBarColor = Color.TRANSPARENT
        }

        try {
            block(hostState)
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                if (activity != null) {
                    LiquidModalRegistry.unregister(activity, hostState)
                }
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
    }
}
