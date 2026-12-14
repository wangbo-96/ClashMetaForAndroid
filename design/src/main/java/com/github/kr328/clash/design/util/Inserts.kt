package com.github.kr328.clash.design.util

import android.content.Context
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.ui.Insets
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 挂在视图 Tag 上的多监听器窗口 Insets 分发器。
 * 解决同一 Activity 内同时存在多个 Design（如单 Activity 多 Tab）时，
 * 多次调用 View.setOnApplyWindowInsetsListener 导致后者覆盖前者的问题。
 */
private class InsetsDispatcher {
    data class Entry(
        val adaptLandscape: Boolean,
        val listener: (Insets) -> Unit,
    )

    val entries = CopyOnWriteArrayList<Entry>()
    @Volatile
    var lastRawInsets: Insets? = null

    fun dispatch(context: Context, rawInsets: Insets) {
        lastRawInsets = rawInsets
        for (entry in entries) {
            val resolved = if (entry.adaptLandscape) rawInsets.landscape(context) else rawInsets
            entry.listener(resolved)
        }
    }
}

private fun extractSystemBarInsets(view: View, compat: WindowInsetsCompat): Insets {
    val insets = compat.getInsets(WindowInsetsCompat.Type.systemBars())

    return if (ViewCompat.getLayoutDirection(view) == ViewCompat.LAYOUT_DIRECTION_LTR) {
        Insets(
            insets.left,
            insets.top,
            insets.right,
            insets.bottom,
        )
    } else {
        Insets(
            insets.right,
            insets.top,
            insets.left,
            insets.bottom,
        )
    }
}

/**
 * 注册窗口 Insets 变化监听器，并返回注销函数。
 * 同一视图可安全注册多个监听器；若该视图之前已收到过 Insets，会立即回放最新值给新监听器。
 */
fun View.addOnInsertsChangedListener(
    adaptLandscape: Boolean = true,
    listener: (Insets) -> Unit
): () -> Unit {
    val dispatcher = (getTag(R.id.tag_insets_dispatcher) as? InsetsDispatcher)
        ?: InsetsDispatcher().also { created ->
            setTag(R.id.tag_insets_dispatcher, created)
            setOnApplyWindowInsetsListener { v, ins ->
                val compat = WindowInsetsCompat.toWindowInsetsCompat(ins)
                val rawInsets = extractSystemBarInsets(v, compat)

                created.dispatch(v.context, rawInsets)

                compat.toWindowInsets()!!
            }
        }

    val entry = InsetsDispatcher.Entry(adaptLandscape, listener)
    dispatcher.entries.add(entry)

    // 视图已派发过窗口 Insets 时立刻同步一次，避免延迟创建的子 Design 错过首帧 Insets
    dispatcher.lastRawInsets?.let { cached ->
        val resolved = if (adaptLandscape) cached.landscape(context) else cached
        listener(resolved)
    }

    requestApplyInsets()

    return {
        dispatcher.entries.remove(entry)
    }
}

fun View.setOnInsertsChangedListener(adaptLandscape: Boolean = true, listener: (Insets) -> Unit) {
    setOnApplyWindowInsetsListener { v, ins ->
        val compat = WindowInsetsCompat.toWindowInsetsCompat(ins)
        val rInsets = extractSystemBarInsets(v, compat)

        listener(if (adaptLandscape) rInsets.landscape(v.context) else rInsets)

        compat.toWindowInsets()!!
    }

    requestApplyInsets()
}
