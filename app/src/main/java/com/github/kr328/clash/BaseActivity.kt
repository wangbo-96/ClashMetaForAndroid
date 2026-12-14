package com.github.kr328.clash

import android.app.ActivityManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.result.contract.ActivityResultContract
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.getSystemService
import com.github.kr328.clash.common.compat.isAllowForceDarkCompat
import com.github.kr328.clash.common.compat.isLightNavigationBarCompat
import com.github.kr328.clash.common.compat.isLightStatusBarsCompat
import com.github.kr328.clash.common.compat.isSystemBarsTranslucentCompat
import com.github.kr328.clash.core.bridge.ClashException
import com.github.kr328.clash.design.Design
import com.github.kr328.clash.design.model.AppAccent
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.DayNight
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.resolveThemedBoolean
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.showExceptionToast
import com.github.kr328.clash.remote.Broadcasts
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.util.ActivityResultLifecycle
import com.github.kr328.clash.util.ApplicationObserver
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.util.*
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import com.github.kr328.clash.design.R

abstract class BaseActivity<D : Design<*>> : AppCompatActivity(),
    CoroutineScope by MainScope(),
    Broadcasts.Observer {
    
    protected val uiStore by lazy { UiStore(this) }
    protected val events = Channel<Event>(Channel.UNLIMITED)
    protected var activityStarted: Boolean = false
    protected val clashRunning: Boolean
        get() = Remote.broadcasts.clashRunning
    /**
     * 当前页面是否承接全局自定义背景层；裁剪页等独立深色画布页面可关闭。
     */
    protected open val supportsGlobalBackdrop: Boolean = true

    /**
     * 是否以“无卡片纯文字二级页”模式铺设背景：
     * true 时对相册图片/渐变施加柔光磨砂底膜保证密集文字清晰；false 时铺设清晰背景配合柔光玻璃卡片。
     */
    protected open val usesFrostedTextBackdrop: Boolean = true

    /**
     * 当前 Activity 底层铺设的全局背景视图，供主界面底部悬浮导航栏实时动态模糊采样使用。
     */
    protected var globalBackdropView: View? = null
        private set

    protected var design: D? = null
        set(value) {
            field = value
            if (value != null) {
                setContentView(wrapWithGlobalBackdrop(value.root))
                applyGlobalBackdrop()
            } else {
                globalBackdropView = null
                setContentView(View(this))
            }
        }

    private var backdropImageView: ImageView? = null
    private var appliedAccent: AppAccent = AppAccent.Mint
    private var pendingAccentRecreate: Boolean = false
    private val backgroundChangeListener: () -> Unit = {
        if (!isDestroyed) {
            val latestAccent = AppBackgroundManager.getEffectiveAccent(this, uiStore)
            if (supportsGlobalBackdrop && latestAccent != appliedAccent) {
                if (activityStarted) {
                    recreateWithoutFlash()
                } else {
                    pendingAccentRecreate = true
                }
            } else {
                applyGlobalBackdrop()
                onGlobalBackgroundUpdated()
            }
        }
    }

    private var defer: (suspend () -> Unit)? = null
    private var deferRunning = false
    private val nextRequestKey = AtomicInteger(0)
    private var dayNight: DayNight = DayNight.Day

    protected abstract suspend fun main()

    fun defer(operation: suspend () -> Unit) {
        this.defer = operation
    }

    suspend fun <I, O> startActivityForResult(
        contracts: ActivityResultContract<I, O>,
        input: I,
    ): O = withContext(Dispatchers.Main) {
        val requestKey = nextRequestKey.getAndIncrement().toString()

        ActivityResultLifecycle().use { lifecycle, start ->
            suspendCoroutine { c ->
                activityResultRegistry.register(requestKey, lifecycle, contracts) {
                    c.resume(it)
                }.apply { start() }.launch(input)
            }
        }
    }

    suspend fun setContentDesign(design: D) {
        suspendCoroutine<Unit> {
            window.decorView.post {
                this.design = design
                it.resume(Unit)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyDayNight()
        AppBackgroundManager.addListener(backgroundChangeListener)

        // Apply excludeFromRecents setting to all app tasks.
        checkNotNull(getSystemService<ActivityManager>()).appTasks.forEach { task ->
            task.setExcludeFromRecents(uiStore.hideFromRecents)
        }

        launch {
            main()
        }
    }

    override fun onStart() {
        super.onStart()
        activityStarted = true
        if (supportsGlobalBackdrop &&
            (pendingAccentRecreate || AppBackgroundManager.getEffectiveAccent(this, uiStore) != appliedAccent)
        ) {
            pendingAccentRecreate = false
            recreateWithoutFlash()
            return
        }
        Remote.broadcasts.addObserver(this)
        applyGlobalBackdrop()
        onGlobalBackgroundUpdated()
        events.trySend(Event.ActivityStart)
    }

    override fun onStop() {
        super.onStop()
        activityStarted = false
        Remote.broadcasts.removeObserver(this)
        events.trySend(Event.ActivityStop)
    }

    override fun onDestroy() {
        AppBackgroundManager.removeListener(backgroundChangeListener)
        design?.cancel()
        cancel()
        super.onDestroy()
    }

    override fun finish() {
        val pendingDefer = defer
        // 无延迟清理任务时同步结束 Activity，确保 Android 14/15 预见式返回退场动画零卡顿衔接
        if (pendingDefer == null) {
            super.finish()
            return
        }

        if (deferRunning) return
        deferRunning = true

        launch {
            try {
                pendingDefer()
            } finally {
                withContext(NonCancellable) {
                    super.finish()
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        if (queryDayNight(newConfig) != dayNight) {
            ApplicationObserver.createdActivities.forEach {
                it.recreate()
            }
        }
    }

    open fun shouldDisplayHomeAsUpEnabled(): Boolean {
        return true
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    override fun onProfileChanged() {
        events.trySend(Event.ProfileChanged)
    }

    override fun onProfileUpdateCompleted(uuid: UUID?) {
        events.trySend(Event.ProfileUpdateCompleted)
    }

    override fun onProfileUpdateFailed(uuid: UUID?, reason: String?) {
        events.trySend(Event.ProfileUpdateFailed)
    }

    override fun onProfileLoaded() {
        events.trySend(Event.ProfileLoaded)
    }

    override fun onServiceRecreated() {
        events.trySend(Event.ServiceRecreated)
    }

    override fun onStarted() {
        events.trySend(Event.ClashStart)
    }

    override fun onStopped(cause: String?) {
        events.trySend(Event.ClashStop)

        if (cause != null && activityStarted) {
            launch {
                design?.showExceptionToast(ClashException(cause))
            }
        }
    }

    private fun queryDayNight(config: Configuration = resources.configuration): DayNight {
        return when (uiStore.darkMode) {
            DarkMode.Auto -> if (config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) DayNight.Night else DayNight.Day
            DarkMode.ForceLight -> DayNight.Day
            DarkMode.ForceDark -> DayNight.Night
        }
    }

    private fun applyDayNight(config: Configuration = resources.configuration) {
        val dayNight = queryDayNight(config)
        val isNight = dayNight == DayNight.Night
        when (dayNight) {
            DayNight.Night -> theme.applyStyle(R.style.AppThemeDark, true)
            DayNight.Day -> theme.applyStyle(R.style.AppThemeLight, true)
        }

        // 叠加与当前背景匹配的莫奈同色系主题 Overlay，让全应用主色/容器色/大卡片/底栏同步和谐变色
        val accent = AppBackgroundManager.getEffectiveAccent(this, uiStore)
        theme.applyStyle(accent.overlayStyleRes(isNight), true)
        appliedAccent = accent

        window.isAllowForceDarkCompat = false
        window.isSystemBarsTranslucentCompat = true
        
        window.statusBarColor = resolveThemedColor(android.R.attr.statusBarColor)
        window.navigationBarColor = resolveThemedColor(android.R.attr.navigationBarColor)

        if (Build.VERSION.SDK_INT >= 23) {
            window.isLightStatusBarsCompat = resolveThemedBoolean(android.R.attr.windowLightStatusBar)
        }

        if (Build.VERSION.SDK_INT >= 27) {
            window.isLightNavigationBarCompat = resolveThemedBoolean(android.R.attr.windowLightNavigationBar)
        }

        this.dayNight = dayNight
    }

    /**
     * 子类可覆写此回调，在全局背景或自定义相册图片变更后即时刷新页内卡片、底栏或摘要文案。
     */
    protected open fun onGlobalBackgroundUpdated() = Unit

    /**
     * 主题强调色变更时无闪烁平滑重建当前 Activity，使所有 XML 主题属性色立即更新。
     */
    @Suppress("DEPRECATION")
    private fun recreateWithoutFlash() {
        recreate()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    /**
     * 在原有 Design 根视图下方套一层全屏背景 ImageView，统一承载全应用预设与相册壁纸。
     */
    private fun wrapWithGlobalBackdrop(contentRoot: View): View {
        if (!supportsGlobalBackdrop) {
            backdropImageView = null
            globalBackdropView = null
            return contentRoot
        }

        (contentRoot.parent as? ViewGroup)?.removeView(contentRoot)

        val backdrop = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val container = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(backdrop)
            addView(
                contentRoot,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        backdropImageView = backdrop
        globalBackdropView = backdrop
        return container
    }

    /**
     * 根据当前存储的背景设置与日夜模式刷新底层全屏背景图。
     */
    private fun applyGlobalBackdrop() {
        val backdrop = backdropImageView ?: return
        if (!supportsGlobalBackdrop) return

        val background = AppBackgroundManager.getEffectiveBackground(this, uiStore)
        val isNight = dayNight == DayNight.Night
        val drawable = AppBackgroundManager.createBackdropDrawable(
            context = this,
            background = background,
            isNight = isNight,
            frostedForTextPage = usesFrostedTextBackdrop,
            version = uiStore.appBackgroundVersion,
        )

        if (drawable != null) {
            backdrop.setImageDrawable(drawable)
            backdrop.visibility = View.VISIBLE
        } else {
            backdrop.setImageDrawable(null)
            backdrop.visibility = View.GONE
        }
    }

    enum class Event {
        ServiceRecreated,
        ActivityStart,
        ActivityStop,
        ClashStop,
        ClashStart,
        ProfileLoaded,
        ProfileChanged,
        ProfileUpdateCompleted,
        ProfileUpdateFailed,
    }
}
