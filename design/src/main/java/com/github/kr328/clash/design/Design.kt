package com.github.kr328.clash.design

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import com.github.kr328.clash.design.ui.Surface
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.addOnInsertsChangedListener
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.resolveThemedColor
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

abstract class Design<R>(val context: Context) :
    CoroutineScope by CoroutineScope(Dispatchers.Unconfined) {
    abstract val root: View

    val surface = Surface()
    val requests: Channel<R> = Channel(Channel.UNLIMITED)

    suspend fun showToast(
        resId: Int,
        duration: ToastDuration,
        configure: Snackbar.() -> Unit = {}
    ) {
        return showToast(context.getString(resId), duration, configure)
    }

    suspend fun showToast(
        message: CharSequence,
        duration: ToastDuration,
        configure: Snackbar.() -> Unit = {}
    ) {
        withContext(Dispatchers.Main) {
            Snackbar.make(
                root,
                message,
                when (duration) {
                    ToastDuration.Short -> Snackbar.LENGTH_SHORT
                    ToastDuration.Long -> Snackbar.LENGTH_LONG
                    ToastDuration.Indefinite -> Snackbar.LENGTH_INDEFINITE
                }
            ).apply {
                animationMode = Snackbar.ANIMATION_MODE_FADE
                configure()
                applyMintFlowToastStyle(this)
            }.show()
        }
    }

    /**
     * 将默认的方正灰底 Snackbar 统一美化为 MintFlow 浅薄荷同色悬浮胶囊样式，
     * 浅色与暗夜主题自动适配，同时兼容无按钮短提示与带操作按钮的提示场景。
     */
    private fun applyMintFlowToastStyle(snackbar: Snackbar) {
        val snackbarView = snackbar.view
        val bgColor = context.resolveThemedColor(R.attr.colorClashToastBackground)
        val strokeColor = context.resolveThemedColor(R.attr.colorClashToastStroke)
        val dotColor = context.resolveThemedColor(R.attr.colorClashToastDot)
        val textColor = context.resolveThemedColor(R.attr.colorClashToastText)
        val actionColor = context.resolveThemedColor(R.attr.colorClashToastAction)
        val cornerRadius = context.getPixels(R.dimen.toast_corner_radius).toFloat()
        val strokeWidth = context.getPixels(R.dimen.card_stroke_width)
        val elevation = context.getPixels(R.dimen.toast_elevation).toFloat()
        val paddingHorizontal = context.getPixels(R.dimen.toast_padding_horizontal)
        val paddingEndWithAction = context.getPixels(R.dimen.toast_padding_end_with_action)
        val dotSize = context.getPixels(R.dimen.toast_dot_size)
        val dotGap = context.getPixels(R.dimen.toast_dot_gap)

        val pillBackground = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            this.cornerRadius = cornerRadius
            setColor(bgColor)
            setStroke(strokeWidth, strokeColor)
        }
        ViewCompat.setBackgroundTintList(snackbarView, null)
        snackbarView.background = pillBackground
        snackbarView.outlineProvider = ViewOutlineProvider.BACKGROUND
        snackbarView.clipToOutline = true
        ViewCompat.setElevation(snackbarView, elevation)
        snackbarView.setPadding(0, 0, 0, 0)

        // 改为居中自适应宽度的胶囊外观，不再占满整行形成笨重灰条
        val rootParams = snackbarView.layoutParams
        if (rootParams != null) {
            rootParams.width = ViewGroup.LayoutParams.WRAP_CONTENT
            when (rootParams) {
                is CoordinatorLayout.LayoutParams -> {
                    rootParams.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                }
                is FrameLayout.LayoutParams -> {
                    rootParams.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                }
            }
            snackbarView.layoutParams = rootParams
        }

        val textView = snackbarView.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
        val actionView = snackbarView.findViewById<TextView>(com.google.android.material.R.id.snackbar_action)
        val hasAction = actionView != null && actionView.visibility == View.VISIBLE && !actionView.text.isNullOrEmpty()

        val contentView = (snackbarView as? ViewGroup)?.getChildAt(0)
        if (contentView != null) {
            contentView.layoutParams?.let { contentParams ->
                contentParams.width = ViewGroup.LayoutParams.WRAP_CONTENT
                contentView.layoutParams = contentParams
            }
            contentView.minimumHeight = 0
            // 垂直留白由 SnackbarContentLayout 自身的 design_snackbar_padding_vertical 控制，避免双重叠加变胖
            contentView.setPaddingRelative(
                paddingHorizontal,
                0,
                if (hasAction) paddingEndWithAction else paddingHorizontal,
                0
            )
        }

        if (textView != null) {
            val dotDrawable = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(dotColor)
                setBounds(0, 0, dotSize, dotSize)
            }
            textView.setCompoundDrawablesRelative(dotDrawable, null, null, null)
            textView.compoundDrawablePadding = dotGap
            textView.setTextColor(textColor)
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                textView.typeface = Typeface.create(textView.typeface, 500, false)
            }
            textView.maxLines = 3
            textView.gravity = Gravity.CENTER_VERTICAL or Gravity.START
            textView.setPadding(0, 0, 0, 0)
            (textView.layoutParams as? LinearLayout.LayoutParams)?.let { textParams ->
                textParams.width = ViewGroup.LayoutParams.WRAP_CONTENT
                textParams.weight = if (hasAction) 1f else 0f
                textView.layoutParams = textParams
            }
        }

        if (actionView != null) {
            actionView.setTextColor(actionColor)
            actionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            actionView.setTypeface(null, Typeface.BOLD)
            actionView.isAllCaps = false
            actionView.minHeight = 0
            actionView.minimumHeight = 0
            actionView.minWidth = 0
            actionView.minimumWidth = 0
            actionView.setPaddingRelative(paddingHorizontal / 2, 0, paddingHorizontal / 2, 0)
        }
    }

    init {
        when (context) {
            is AppCompatActivity -> {
                // 使用多监听器 Insets 分发器，避免单 Activity 内嵌入多个 Design 时互相覆盖监听
                val removeListener = context.window.decorView.addOnInsertsChangedListener {
                    if (surface.insets != it) {
                        surface.insets = it
                    }
                }

                coroutineContext[Job]?.invokeOnCompletion {
                    removeListener()
                }
            }
        }
    }
}