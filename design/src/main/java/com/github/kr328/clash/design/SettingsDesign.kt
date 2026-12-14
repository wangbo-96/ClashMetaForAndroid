package com.github.kr328.clash.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.design.databinding.DesignAboutBinding
import com.github.kr328.clash.design.databinding.DesignSettingsBinding
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.applyEmbedded
import com.github.kr328.clash.design.util.applyFrom
import com.github.kr328.clash.design.util.bindAppBarElevation
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.root
import com.github.kr328.clash.design.view.IosIconBadgeDrawable
import com.github.kr328.clash.design.view.SoftGlassDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * 设置入口界面设计（方案一 · 晶透悬浮态），支持独立 SettingsActivity 与主壳内嵌两种模式。
 * 顶部展示实时背景缩略图预览卡，下方承接双分组液态玻璃卡片与右侧实时状态摘要。
 */
class SettingsDesign(
    context: Context,
    val embeddedInMain: Boolean = false,
) : Design<SettingsDesign.Request>(context) {
    enum class Request {
        StartBackground,
        StartApp,
        StartNetwork,
        StartOverride,
        StartMetaFeature,
        StartHelp,
        CheckUpdate,
        StartAbout,
    }

    private val binding = DesignSettingsBinding
        .inflate(context.layoutInflater, context.root, false)

    private val colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)
    private val colorTextPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    private val colorCardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    private val colorPrimaryContainer = context.resolveThemedColor(R.attr.colorClashPrimaryContainer)
    private val colorOnPrimaryContainer = context.resolveThemedColor(R.attr.colorClashOnPrimaryContainer)
    private val colorHeroStart = context.resolveThemedColor(R.attr.colorClashHeroStart)
    private val colorHeroEnd = context.resolveThemedColor(R.attr.colorClashHeroEnd)
    private val cardStrokeWidthPx = context.getPixels(R.dimen.card_stroke_width)
    private val cardRadiusPx = context.getPixels(R.dimen.main_section_card_radius).toFloat()
    private val density = context.resources.displayMetrics.density
    private val swatchCornerRadiusPx = density * 12f

    private val glassCards = listOf(
        binding.settingsAppearanceCard,
        binding.settingsCoreCard,
        binding.settingsInfoCard,
    )
    private val dividers = listOf(
        binding.divider1,
        binding.divider2,
        binding.divider3,
        binding.divider4,
        binding.divider5,
    )
    private val iconBadges = listOf(
        binding.settingsAppBadge to binding.settingsAppIcon,
        binding.settingsNetworkBadge to binding.settingsNetworkIcon,
        binding.settingsOverrideBadge to binding.settingsOverrideIcon,
        binding.settingsMetaBadge to binding.settingsMetaIcon,
        binding.settingsHelpBadge to binding.settingsHelpIcon,
        binding.settingsUpdateBadge to binding.settingsUpdateIcon,
        binding.settingsAboutBadge to binding.settingsAboutIcon,
    )

    /**
     * 嵌入主壳时在滚动区域底部预留悬浮导航栏避让高度；独立页面模式为 0。
     */
    val bottomClearance: Float = if (embeddedInMain) {
        context.getPixels(R.dimen.main_bottom_nav_clearance).toFloat()
    } else {
        0f
    }

    override val root: View
        get() = binding.root

    /**
     * 更新“检查更新”行的右侧状态文案（例如正在检查 / 已是最新 / 发现新版本）。
     */
    suspend fun setUpdateSummary(summary: String?) {
        withContext(Dispatchers.Main) {
            if (summary.isNullOrBlank()) {
                binding.checkUpdateSubtext.visibility = View.GONE
            } else {
                binding.checkUpdateSubtext.visibility = View.VISIBLE
                binding.checkUpdateSubtext.text = summary
            }
        }
    }

    /**
     * 设置“关于”行的右侧应用版本号文案（例如 v2.11.38）。
     */
    suspend fun setAppVersion(versionName: String?) {
        withContext(Dispatchers.Main) {
            val trimmed = versionName?.trim().orEmpty()
            val formatted = when {
                trimmed.isEmpty() -> null
                trimmed.startsWith("v", ignoreCase = true) -> trimmed
                else -> "v$trimmed"
            }
            if (formatted == null) {
                binding.aboutSubtext.visibility = View.GONE
            } else {
                binding.aboutSubtext.visibility = View.VISIBLE
                binding.aboutSubtext.text = formatted
            }
        }
    }

    /**
     * 刷新“外观与背景”副标题、应用暗黑模式与网络 VPN/代理模式实时状态摘要。
     */
    fun refreshSummary(
        uiStore: UiStore,
        vpnEnabled: Boolean = uiStore.enableVpn,
    ) {
        val background = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)

        val backgroundTitle = context.getString(background.titleRes)
        val appearanceModeLabel = context.getString(
            if (isNight) R.string.settings_liquid_mode_dark else R.string.settings_liquid_mode_light
        )
        binding.settingsAppearanceSubtitle.text = context.getString(
            R.string.settings_liquid_appearance_subtitle_format,
            backgroundTitle,
            appearanceModeLabel,
        )

        val darkModeLabelRes = when (uiStore.darkMode) {
            DarkMode.Auto -> R.string.settings_liquid_dark_mode_auto
            DarkMode.ForceLight -> R.string.settings_liquid_mode_light
            DarkMode.ForceDark -> R.string.settings_liquid_mode_dark
        }
        binding.settingsAppStatus.setText(darkModeLabelRes)

        val networkModeLabelRes = if (vpnEnabled) {
            R.string.settings_liquid_network_vpn
        } else {
            R.string.settings_liquid_network_proxy
        }
        binding.settingsNetworkStatus.setText(networkModeLabelRes)
    }

    /**
     * 弹出应用与内核版本关于对话框。
     */
    suspend fun showAbout(versionName: String) {
        // 弹出关于弹窗时，同时给品牌 Logo 套上清透水晶玻璃圆环，与首页品牌徽章保持一致
        val isNight = AppBackgroundManager.isNightTheme(context)
        withContext(Dispatchers.Main) {
            val aboutBinding = DesignAboutBinding.inflate(context.layoutInflater).apply {
                this.versionName = versionName
            }
            IosIconBadgeDrawable.applyToBadge(
                badgeContainer = aboutBinding.aboutLogoBadge,
                iconView = null,
                tone = IosIconBadgeDrawable.Tone.BrandCrystal,
                isNight = isNight,
                shape = IosIconBadgeDrawable.Shape.Circle,
            )

            AlertDialog.Builder(context)
                .setView(aboutBinding.root)
                .show()
        }
    }

    /**
     * 刷新设置页三张液态玻璃卡片、外观实时预览色块、柔光细分割线、图标徽章与状态摘要。
     */
    fun refreshBackgroundStyle(uiStore: UiStore) {
        binding.activityBarLayout.refreshBackgroundStyle()
        val background = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)
        val version = uiStore.appBackgroundVersion

        for (card in glassCards) {
            SoftGlassDrawable.applyToMaterialCard(
                card = card,
                cornerRadiusPx = cardRadiusPx,
                background = background,
                isNight = isNight,
                version = version,
                defaultSurfaceColor = colorSurface,
                defaultBorderColor = colorCardBorder,
                defaultStrokeWidthPx = cardStrokeWidthPx,
            )
        }

        val customSwatchBitmap = if (background == AppBackground.CustomImage) {
            AppBackgroundManager.getRawCustomBitmap(context, version)
                ?: AppBackgroundManager.getSoftGlassBitmap(context, isNight, version)
        } else {
            null
        }
        binding.settingsAppearanceSwatch.background = AppearanceSwatchDrawable(
            cornerRadiusPx = swatchCornerRadiusPx,
            background = background,
            isNight = isNight,
            customBitmap = customSwatchBitmap,
            primaryColor = colorPrimary,
            primaryContainerColor = colorPrimaryContainer,
            onPrimaryContainerColor = colorOnPrimaryContainer,
            heroStartColor = colorHeroStart,
            heroEndColor = colorHeroEnd,
            borderColor = colorCardBorder,
            density = density,
        )

        // 玻璃卡片内部分割线采用极柔和半透明细线，避免硬灰线破坏通透层次
        val dividerColor = if (!background.isCustomVisual) {
            ColorUtils.setAlphaComponent(colorCardBorder, if (isNight) 150 else 175)
        } else if (isNight) {
            Color.argb(24, 255, 255, 255)
        } else {
            Color.argb(18, 15, 35, 32)
        }
        for (divider in dividers) {
            divider.setBackgroundColor(dividerColor)
        }

        // 为设置页 7 个入口统一套用当前主题色 iOS 26 液态玻璃圆角徽章
        for ((badge, icon) in iconBadges) {
            IosIconBadgeDrawable.applyToBadge(
                badgeContainer = badge,
                iconView = icon,
                tone = IosIconBadgeDrawable.Tone.Primary,
                isNight = isNight,
            )
        }

        refreshSummary(uiStore)
    }

    /**
     * 将设置页滚动区域平滑滚动回顶部。
     */
    fun scrollToTop() {
        binding.scrollRoot.smoothScrollTo(0, 0)
    }

    init {
        binding.self = this

        if (embeddedInMain) {
            binding.activityBarLayout.applyEmbedded(context.getString(R.string.settings))
        } else {
            binding.activityBarLayout.applyFrom(context)
        }

        // 统一顶部标题为 20sp 清晰粗体，与代理、配置页悬浮标题视觉齐平
        binding.activityBarLayout.findViewById<TextView>(R.id.activity_bar_title_view)?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(colorTextPrimary)
            letterSpacing = -0.01f
        }

        binding.scrollRoot.bindAppBarElevation(binding.activityBarLayout)
        binding.scrollRoot.addOnScrollChangedListener { _, _, _, _, _ ->
            if (AppBackgroundManager.getEffectiveBackground(context) == AppBackground.CustomImage) {
                for (card in glassCards) {
                    card.getChildAt(0)?.invalidate()
                }
            }
        }
        refreshBackgroundStyle(UiStore(context))
    }

    fun request(request: Request) {
        requests.trySend(request)
    }

    /**
     * “外观与背景”快捷卡左侧 40dp 实时预览缩略色块：
     * - 预设背景渲染真实对角渐变与柔和光晕；
     * - 相册自定义图片渲染等比裁剪缩略图（加载失败自动平滑回退）；
     * - 默认主题渲染主题薄荷柔和光球；
     * 并在外圈统一叠加液态玻璃镜面弧光与对角菲涅尔高光细边。
     */
    private class AppearanceSwatchDrawable(
        private val cornerRadiusPx: Float,
        private val background: AppBackground,
        private val isNight: Boolean,
        private val customBitmap: Bitmap?,
        private val primaryColor: Int,
        private val primaryContainerColor: Int,
        private val onPrimaryContainerColor: Int,
        private val heroStartColor: Int,
        private val heroEndColor: Int,
        private val borderColor: Int,
        private val density: Float,
    ) : Drawable() {
        private val rimWidthPx = density * 1.15f
        private val outerDefWidthPx = density * 0.7f

        private val swatchRect = RectF()
        private val rimRect = RectF()
        private val domeRect = RectF()
        private val clipPath = Path()
        private val bitmapMatrix = Matrix()

        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = primaryContainerColor
        }
        private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val orbHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val outerDefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = outerDefWidthPx
        }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = rimWidthPx
        }

        private var useCustomPhoto = false

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            if (bounds.isEmpty) return

            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()
            val w = (r - l).coerceAtLeast(1f)
            val h = (b - t).coerceAtLeast(1f)
            val minSide = min(w, h)

            swatchRect.set(l, t, r, b)
            clipPath.reset()
            clipPath.addRoundRect(swatchRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

            val halfRim = rimWidthPx * 0.5f
            rimRect.set(l + halfRim, t + halfRim, r - halfRim, b - halfRim)

            val domeInsetX = minSide * 0.10f
            domeRect.set(
                l + domeInsetX,
                t + density * 0.9f,
                r - domeInsetX,
                t + h * 0.46f,
            )

            val validPhoto = background == AppBackground.CustomImage &&
                customBitmap != null &&
                !customBitmap.isRecycled &&
                customBitmap.width > 0 &&
                customBitmap.height > 0
            useCustomPhoto = validPhoto

            if (validPhoto && customBitmap != null) {
                val bmpW = customBitmap.width.toFloat()
                val bmpH = customBitmap.height.toFloat()
                val scale = max(w / bmpW, h / bmpH)
                val dx = l + (w - bmpW * scale) * 0.5f
                val dy = t + (h - bmpH * scale) * 0.5f
                bitmapMatrix.reset()
                bitmapMatrix.setScale(scale, scale)
                bitmapMatrix.postTranslate(dx, dy)
            }

            // 同时准备好渐变/默认光球底色（即便自定义图被意外回收也能平滑回退）
            configureGradientShaders(l, t, r, b, w, h, minSide)

            domePaint.shader = LinearGradient(
                0f, domeRect.top, 0f, domeRect.bottom,
                Color.argb(if (isNight) 54 else 118, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )

            outerDefPaint.color = if (isNight) {
                Color.argb(42, 255, 255, 255)
            } else {
                ColorUtils.setAlphaComponent(borderColor, 175)
            }

            val rimMidAlpha = when {
                isNight -> 90
                background == AppBackground.PureMinimal -> 36
                else -> 64
            }
            rimPaint.shader = if (isNight) {
                LinearGradient(
                    l, t, r, b,
                    intArrayOf(
                        Color.argb(178, 255, 255, 255),
                        ColorUtils.setAlphaComponent(primaryColor, rimMidAlpha),
                        Color.argb(118, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            } else {
                LinearGradient(
                    l, t, r, b,
                    intArrayOf(
                        Color.argb(245, 255, 255, 255),
                        ColorUtils.setAlphaComponent(primaryColor, rimMidAlpha),
                        Color.argb(215, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
        }

        private fun configureGradientShaders(
            l: Float,
            t: Float,
            r: Float,
            b: Float,
            w: Float,
            h: Float,
            minSide: Float,
        ) {
            val paletteColors = background.paletteColors(isNight)
            if (paletteColors.size >= 2) {
                basePaint.shader = LinearGradient(
                    l, t, r, b,
                    paletteColors,
                    null,
                    Shader.TileMode.CLAMP,
                )
                applyPresetBloom(l, t, w, h, minSide)
            } else {
                // Default 背景或自定义图缺失回退：渲染柔和薄荷/主题色渐变光球
                if (isNight) {
                    val baseStart = ColorUtils.blendARGB(Color.rgb(12, 26, 24), primaryContainerColor, 0.50f)
                    val baseEnd = Color.rgb(8, 18, 17)
                    basePaint.shader = LinearGradient(l, t, r, b, baseStart, baseEnd, Shader.TileMode.CLAMP)
                    orbPaint.shader = RadialGradient(
                        l + w * 0.48f,
                        t + h * 0.46f,
                        minSide * 0.64f,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(onPrimaryContainerColor, 176),
                            ColorUtils.setAlphaComponent(primaryColor, 84),
                            Color.TRANSPARENT,
                        ),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    orbHighlightPaint.shader = RadialGradient(
                        l + w * 0.34f,
                        t + h * 0.30f,
                        minSide * 0.36f,
                        Color.argb(70, 255, 255, 255),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                } else {
                    val baseStart = ColorUtils.blendARGB(Color.WHITE, primaryContainerColor, 0.62f)
                    val baseEnd = ColorUtils.blendARGB(primaryContainerColor, heroStartColor, 0.24f)
                    basePaint.shader = LinearGradient(l, t, r, b, baseStart, baseEnd, Shader.TileMode.CLAMP)
                    orbPaint.shader = RadialGradient(
                        l + w * 0.64f,
                        t + h * 0.68f,
                        minSide * 0.80f,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(heroEndColor, 134),
                            ColorUtils.setAlphaComponent(heroStartColor, 58),
                            Color.TRANSPARENT,
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    orbHighlightPaint.shader = RadialGradient(
                        l + w * 0.28f,
                        t + h * 0.26f,
                        minSide * 0.66f,
                        Color.argb(185, 255, 255, 255),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                }
            }
        }

        private fun applyPresetBloom(
            l: Float,
            t: Float,
            w: Float,
            h: Float,
            minSide: Float,
        ) {
            if (isNight) {
                val (coreColor, midColor) = when (background) {
                    AppBackground.MintMist ->
                        Color.argb(176, 94, 234, 212) to Color.argb(82, 20, 184, 166)
                    AppBackground.OceanBreeze ->
                        Color.argb(172, 125, 211, 252) to Color.argb(82, 2, 132, 199)
                    AppBackground.TwilightLavender ->
                        Color.argb(168, 221, 214, 254) to Color.argb(84, 124, 58, 237)
                    AppBackground.WarmPeach ->
                        Color.argb(168, 253, 191, 163) to Color.argb(82, 223, 98, 50)
                    AppBackground.SoftPaper ->
                        Color.argb(132, 231, 213, 188) to Color.argb(58, 142, 114, 77)
                    AppBackground.PureMinimal ->
                        Color.argb(110, 203, 213, 225) to Color.argb(46, 71, 85, 105)
                    else -> Color.TRANSPARENT to Color.TRANSPARENT
                }
                orbPaint.shader = RadialGradient(
                    l + w * 0.48f,
                    t + h * 0.46f,
                    minSide * 0.62f,
                    intArrayOf(coreColor, midColor, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
                orbHighlightPaint.shader = RadialGradient(
                    l + w * 0.34f,
                    t + h * 0.30f,
                    minSide * 0.36f,
                    Color.argb(68, 255, 255, 255),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            } else {
                val (washCore, washMid) = when (background) {
                    AppBackground.MintMist ->
                        Color.argb(126, 45, 212, 191) to Color.argb(54, 110, 231, 183)
                    AppBackground.OceanBreeze ->
                        Color.argb(122, 56, 189, 248) to Color.argb(52, 125, 211, 252)
                    AppBackground.TwilightLavender ->
                        Color.argb(118, 167, 139, 250) to Color.argb(52, 196, 181, 253)
                    AppBackground.WarmPeach ->
                        Color.argb(114, 251, 146, 60) to Color.argb(50, 253, 186, 116)
                    AppBackground.SoftPaper ->
                        Color.argb(78, 200, 172, 133) to Color.argb(36, 214, 198, 170)
                    AppBackground.PureMinimal ->
                        Color.argb(72, 203, 213, 225) to Color.argb(30, 226, 232, 240)
                    else -> Color.TRANSPARENT to Color.TRANSPARENT
                }
                orbPaint.shader = RadialGradient(
                    l + w * 0.68f,
                    t + h * 0.72f,
                    minSide * 0.85f,
                    intArrayOf(washCore, washMid, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                orbHighlightPaint.shader = RadialGradient(
                    l + w * 0.28f,
                    t + h * 0.26f,
                    minSide * 0.68f,
                    Color.argb(180, 255, 255, 255),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            }
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return

            canvas.save()
            canvas.clipPath(clipPath)

            if (useCustomPhoto && customBitmap != null && !customBitmap.isRecycled) {
                canvas.drawBitmap(customBitmap, bitmapMatrix, bitmapPaint)
            } else {
                canvas.drawRoundRect(swatchRect, cornerRadiusPx, cornerRadiusPx, basePaint)
                if (orbPaint.shader != null) {
                    canvas.drawRoundRect(swatchRect, cornerRadiusPx, cornerRadiusPx, orbPaint)
                }
                if (orbHighlightPaint.shader != null) {
                    canvas.drawRoundRect(swatchRect, cornerRadiusPx, cornerRadiusPx, orbHighlightPaint)
                }
            }

            canvas.drawRoundRect(domeRect, domeRect.height() * 0.55f, domeRect.height() * 0.55f, domePaint)
            canvas.restore()

            val rimRadius = (cornerRadiusPx - rimWidthPx * 0.5f).coerceAtLeast(2f)
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, outerDefPaint)
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, rimPaint)
        }

        override fun setAlpha(alpha: Int) {
            bitmapPaint.alpha = alpha
            basePaint.alpha = alpha
            orbPaint.alpha = alpha
            orbHighlightPaint.alpha = alpha
            domePaint.alpha = alpha
            outerDefPaint.alpha = alpha
            rimPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bitmapPaint.colorFilter = colorFilter
            basePaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
