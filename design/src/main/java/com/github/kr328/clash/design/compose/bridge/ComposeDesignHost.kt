package com.github.kr328.clash.design.compose.bridge

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.Design
import com.github.kr328.clash.design.compose.components.LiquidModalHost
import com.github.kr328.clash.design.compose.components.LiquidModalHostState
import com.github.kr328.clash.design.compose.components.LiquidToastHost
import com.github.kr328.clash.design.compose.components.LiquidToastHostState
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.dialog.LiquidModalRegistry
import com.github.kr328.clash.design.compose.dialog.findActivity
import com.github.kr328.clash.design.compose.glass.LiquidBackdropContainer
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.store.UiStore

/**
 * 嵌入主壳 4 页签的 Compose 子页面内容协议：
 * 允许 `MainDesign.attachTabViews` 解包并直接把 Proxy / Profiles / Settings
 * 渲染在同一个 `ComposeView` 与同一个 `contentBackdrop` 树中，使底部悬浮液态导航栏
 * 能够实时折射 4 个页签的动态像素。
 */
interface ComposeTabContentProvider {
    @Composable
    fun TabContent()
}

/**
 * 供 `embeddedInMain = true` 的子页签返回给 `MainActivity` 的轻量占位视图，
 * 避免为每个页签创建独立 `ComposeView` 割裂 Backdrop 采样树。
 */
class ComposeTabMarkerView(
    context: Context,
    private val contentProvider: @Composable () -> Unit,
) : View(context), ComposeTabContentProvider {
    @Composable
    override fun TabContent() {
        contentProvider()
    }
}

/**
 * 触发与系统预见式返回一致的页面返回动作（优先经由 [ComponentActivity.onBackPressedDispatcher]）。
 */
fun Context.navigateBack() {
    when (val activity = findActivity()) {
        is ComponentActivity -> activity.onBackPressedDispatcher.onBackPressed()
        is Activity -> @Suppress("DEPRECATION") activity.onBackPressed()
    }
}

/**
 * 为继承自 [Design] 的页面创建统一单树 Compose 根视图（Phase 1–4 零 Activity 破坏桥接层）：
 * - 当 [embeddedInMain] 为 `true` 时，返回实现 [ComposeTabContentProvider] 的 [ComposeTabMarkerView]，
 *   挂载到主壳共享的 `LocalLiquidModalHostState` / `LocalLiquidToastHostState`；
 * - 当 [embeddedInMain] 为 `false` 时，返回单一 [ComposeView]，内置 [ClashLiquidTheme]、
 *   三层 [LiquidBackdropContainer]（含全局壁纸与 `contentBackdrop`）、[LiquidToastHost] 与 [LiquidModalHost]，
 *   并自动向 [LiquidModalRegistry] 注册模态宿主、向 [Design] 同步绑定 Toast 宿主（避免 `init` 阶段
 *   调用 `showToast` 发生时序竞争）。
 */
fun Design<*>.createComposeRoot(
    embeddedInMain: Boolean = false,
    showGlobalWallpaper: Boolean = !embeddedInMain,
    frostedForTextPage: Boolean = true,
    toastBottomOffset: Dp = 20.dp,
    content: @Composable (modalHostState: LiquidModalHostState, toastHostState: LiquidToastHostState) -> Unit,
): View {
    if (embeddedInMain) {
        return ComposeTabMarkerView(context) {
            val modalHostState = LocalLiquidModalHostState.current
            val toastHostState = LocalLiquidToastHostState.current

            DisposableEffect(this@createComposeRoot, toastHostState) {
                attachLiquidToastHost(toastHostState)
                onDispose {
                    detachLiquidToastHost(toastHostState)
                }
            }

            content(modalHostState, toastHostState)
        }
    }

    // 同步提前创建并挂载 Toast / Modal 宿主，确保 Design.init 中立即发起的 showToast 也能命中 Compose 宿主
    val modalHostState = LiquidModalHostState()
    val toastHostState = LiquidToastHostState()
    attachLiquidToastHost(toastHostState)

    return ComposeView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent {
            val uiStore = remember(context) { UiStore(context) }

            DisposableEffect(context, modalHostState, toastHostState) {
                val activity = context.findActivity()
                if (activity != null) {
                    LiquidModalRegistry.register(activity, modalHostState)
                }
                attachLiquidToastHost(toastHostState)
                onDispose {
                    if (activity != null) {
                        LiquidModalRegistry.unregister(activity, modalHostState)
                    }
                    detachLiquidToastHost(toastHostState)
                }
            }

            ClashLiquidTheme(uiStore = uiStore) {
                CompositionLocalProvider(
                    LocalLiquidModalHostState provides modalHostState,
                    LocalLiquidToastHostState provides toastHostState,
                ) {
                    if (showGlobalWallpaper) {
                        LiquidBackdropContainer(
                            frostedForTextPage = frostedForTextPage,
                            overlay = {
                                // 先渲染模态弹窗再渲染 Toast，确保弹窗内操作（如复制密钥）触发的 Toast 浮在遮罩之上
                                LiquidModalHost(hostState = modalHostState)
                                LiquidToastHost(
                                    hostState = toastHostState,
                                    bottomOffset = toastBottomOffset,
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                            },
                        ) {
                            content(modalHostState, toastHostState)
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            content(modalHostState, toastHostState)
                            LiquidModalHost(hostState = modalHostState)
                            LiquidToastHost(
                                hostState = toastHostState,
                                bottomOffset = toastBottomOffset,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
        }
    }
}
