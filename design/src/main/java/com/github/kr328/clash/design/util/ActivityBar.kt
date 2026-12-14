package com.github.kr328.clash.design.util

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.view.ActivityBarLayout

fun ActivityBarLayout.applyFrom(context: Context) {
    if (context is Activity) {
        findViewById<ImageView>(R.id.activity_bar_close_view)?.apply {
            setOnClickListener {
                // 优先走 OnBackPressedDispatcher，保持与系统预见式返回完全一致的返回链
                if (context is ComponentActivity) {
                    context.onBackPressedDispatcher.onBackPressed()
                } else {
                    @Suppress("DEPRECATION")
                    context.onBackPressed()
                }
            }
        }
        findViewById<TextView>(R.id.activity_bar_title_view)?.apply {
            text = context.title
        }
    }
}

/**
 * 将顶部栏配置为嵌入主壳 Tab 模式：隐藏返回箭头，设置页签标题并补齐左侧对齐边距。
 */
fun ActivityBarLayout.applyEmbedded(title: CharSequence) {
    findViewById<ImageView>(R.id.activity_bar_close_view)?.visibility = View.GONE
    findViewById<TextView>(R.id.activity_bar_title_view)?.apply {
        text = title
        setPaddingRelative(
            context.getPixels(R.dimen.main_padding_horizontal),
            paddingTop,
            paddingEnd,
            paddingBottom
        )
    }
}
