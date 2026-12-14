package com.github.kr328.clash.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import com.github.kr328.clash.design.compose.components.LiquidToastHostState
import com.github.kr328.clash.design.ui.Surface
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.addOnInsertsChangedListener
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.view.LiquidGlassToastDrawable
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

abstract class Design<R>(val context: Context) :
    CoroutineScope by CoroutineScope(Dispatchers.Unconfined) {
    abstract val root: View

    val surface = Surface()
    val requests: Channel<R> = Channel(Channel.UNLIMITED)

    @Volatile
    private var attachedToastHostState: LiquidToastHostState? = null

    internal fun attachLiquidToastHost(hostState: LiquidToastHostState) {
        attachedToastHostState = hostState
    }

    internal fun detachLiquidToastHost(hostState: LiquidToastHostState) {
        if (attachedToastHostState === hostState) {
            attachedToastHostState = null
        }
    }

    suspend fun showLiquidToast(
        message: CharSequence,
        duration: ToastDuration,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        val host = attachedToastHostState
        if (host != null) {
            withContext(Dispatchers.Main.immediate) {
                host.enqueue(
                    message = message.toString(),
                    duration = duration,
                    actionLabel = actionLabel,
                    onAction = onAction,
                )
            }
            return
        }
        showToast(message, duration) {
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                setAction(actionLabel) { onAction() }
            }
        }
    }

    suspend fun showToast(
        resId: Int,
        duration: ToastDuration,
        configure: Snackbar.() -> Unit = EMPTY_SNACKBAR_CONFIG
    ) {
        return showToast(context.getString(resId), duration, configure)
    }

    suspend fun showToast(
        message: CharSequence,
        duration: ToastDuration,
        configure: Snackbar.() -> Unit = EMPTY_SNACKBAR_CONFIG
    ) {
        val composeHost = attachedToastHostState
        if (configure === EMPTY_SNACKBAR_CONFIG && composeHost != null) {
            withContext(Dispatchers.Main.immediate) {
                composeHost.enqueue(
                    message = message.toString(),
                    duration = duration,
                )
            }
            return
        }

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
                applyLiquidGlassToastStyle(this)
            }.show()
        }
    }

    /**
     * 将 Snackbar 统一升级为仿 iOS 26 液态玻璃悬浮胶囊样式：
     * - 实时采样并模糊胶囊背后壁纸与页面内容，叠合清透水晶折光与对角菲涅尔高光边；
     * - 左侧采用主题色微发光玻璃晶珠状态点，支持无按钮短提示与带操作按钮两种布局；
     * - 入场附带轻柔三次贝塞尔弹性浮现动效，退场自动释放实时模糊缓存。
     */
    private fun applyLiquidGlassToastStyle(snackbar: Snackbar) {
        val snackbarView = snackbar.view
        val density = context.resources.displayMetrics.density
        val background = AppBackgroundManager.getEffectiveBackground(context)
        val isNight = AppBackgroundManager.isNightTheme(context)
        val dotColor = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
        val textColor = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
        val actionColor = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
        val elevation = context.getPixels(R.dimen.toast_elevation).toFloat()
        val paddingHorizontal = context.getPixels(R.dimen.toast_padding_horizontal)
        val paddingEndWithAction = context.getPixels(R.dimen.toast_padding_end_with_action)
        val dotSize = (density * 10.5f).toInt().coerceAtLeast(context.getPixels(R.dimen.toast_dot_size))
        val dotGap = context.getPixels(R.dimen.toast_dot_gap)

        // 定位位于 Toast 背后的全局壁纸与页面根容器，供实时模糊背景采样
        val parentFrame = root.parent as? ViewGroup
        val backdropView = if (parentFrame != null && parentFrame.childCount >= 2 && parentFrame.getChildAt(0) !== root) {
            parentFrame.getChildAt(0)
        } else {
            null
        }
        val contentContainer = root as? ViewGroup

        val glassDrawable = LiquidGlassToastDrawable(
            hostView = snackbarView,
            backdropView = backdropView,
            contentContainer = contentContainer,
            background = background,
            isNight = isNight,
        ).apply {
            // 入场先以圆润小液珠起手，随后沿三次贝塞尔曲线横向舒展摊开
            setMorphProgress(0f)
        }

        ViewCompat.setBackgroundTintList(snackbarView, null)
        snackbarView.background = glassDrawable
        snackbarView.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val rect = glassDrawable.currentOutlineRect
                if (rect.width() > 2f && rect.height() > 2f) {
                    outline.setRoundRect(
                        rect.left.roundToInt(),
                        rect.top.roundToInt(),
                        rect.right.roundToInt(),
                        rect.bottom.roundToInt(),
                        glassDrawable.pillCornerRadiusPx
                    )
                } else if (view.width > 0 && view.height > 0) {
                    outline.setRoundRect(0, 0, view.width, view.height, glassDrawable.pillCornerRadiusPx)
                }
            }
        }
        snackbarView.clipToOutline = true
        ViewCompat.setElevation(snackbarView, elevation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // 浅色玻璃采用柔和微阴影，避免生硬黑框；深色模式保留清晰景深
            val shadowColor = if (isNight) Color.argb(140, 0, 0, 0) else Color.argb(58, 15, 23, 42)
            snackbarView.outlineAmbientShadowColor = shadowColor
            snackbarView.outlineSpotShadowColor = shadowColor
        }
        snackbarView.setPadding(0, 0, 0, 0)

        val contentView = (snackbarView as? ViewGroup)?.getChildAt(0)
        // 水滴尚未摊开前先隐藏内部文案，避免文字溢出圆珠边缘
        contentView?.alpha = 0f

        // 在 Toast 存活期间监听窗口重绘刷新实时模糊，并播放三次贝塞尔水滴摊开入场动效
        var selfInvalidated = false
        var entranceAnimator: ValueAnimator? = null
        val preDrawListener = ViewTreeObserver.OnPreDrawListener {
            if (snackbarView.visibility != View.VISIBLE || snackbarView.width <= 0 || snackbarView.height <= 0) {
                return@OnPreDrawListener true
            }
            if (selfInvalidated) {
                selfInvalidated = false
                return@OnPreDrawListener true
            }
            selfInvalidated = true
            snackbarView.invalidate()
            true
        }
        snackbarView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.viewTreeObserver.addOnPreDrawListener(preDrawListener)
                entranceAnimator?.cancel()
                v.translationY = density * 10f

                entranceAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 480L
                    interpolator = LinearInterpolator()
                    addUpdateListener { anim ->
                        val rawT = anim.animatedValue as Float
                        glassDrawable.setMorphProgress(rawT)
                        v.invalidateOutline()

                        // 三次缓出上浮，配合液珠舒展同时浮至悬停位
                        val inv = 1f - rawT
                        val riseEase = 1f - inv * inv * inv
                        v.translationY = density * 10f * (1f - riseEase)

                        // 水滴展开过 34% 后内容轻柔浮现并微弹落位
                        if (contentView != null) {
                            val textReveal = ((rawT - 0.34f) / 0.48f).coerceIn(0f, 1f)
                            contentView.alpha = textReveal
                            contentView.scaleX = 0.90f + 0.10f * textReveal
                            contentView.scaleY = 0.94f + 0.06f * textReveal
                        }
                    }
                    start()
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                entranceAnimator?.cancel()
                entranceAnimator = null
                if (v.viewTreeObserver.isAlive) {
                    v.viewTreeObserver.removeOnPreDrawListener(preDrawListener)
                }
                glassDrawable.release()
            }
        })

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
            val dotDrawable = LiquidGlassToastDrawable.LuminousDotDrawable(
                dotColor = dotColor,
                sizePx = dotSize,
            )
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

    companion object {
        private val EMPTY_SNACKBAR_CONFIG: Snackbar.() -> Unit = {}
    }
}