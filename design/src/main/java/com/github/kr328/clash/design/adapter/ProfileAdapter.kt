package com.github.kr328.clash.design.adapter

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.databinding.AdapterProfileBinding
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.ProfilePageState
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ObservableCurrentTime
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.toBytesString
import com.github.kr328.clash.design.view.IosIconBadgeDrawable
import com.github.kr328.clash.design.view.SoftGlassDrawable
import com.github.kr328.clash.service.model.Profile
import java.util.Date
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 配置文件列表适配器：采用方案一（晶透悬浮态）iOS 26 液态玻璃卡片呈现激活与未激活配置。
 */
class ProfileAdapter(
    private val context: Context,
    private val onClicked: (Profile) -> Unit,
    private val onMenuClicked: (Profile) -> Unit,
) : RecyclerView.Adapter<ProfileAdapter.Holder>() {
    class Holder(val binding: AdapterProfileBinding) : RecyclerView.ViewHolder(binding.root)

    private val currentTime = ObservableCurrentTime()
    private val density = context.resources.displayMetrics.density
    private val cardRadiusPx = context.getPixels(R.dimen.main_section_card_radius).toFloat()
    private val cardStrokeWidthPx = context.getPixels(R.dimen.card_stroke_width)
    private val expireMarginStartPx = (density * 10f).roundToInt()

    // 预解析当前主题语义色，跟随莫奈主题 Overlay 与日夜模式自适应
    private val colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private val colorOnPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorOnPrimary)
    private val colorOnPrimaryContainer = context.resolveThemedColor(R.attr.colorClashOnPrimaryContainer)
    private val colorHeroStart = context.resolveThemedColor(R.attr.colorClashHeroStart)
    private val colorHeroEnd = context.resolveThemedColor(R.attr.colorClashHeroEnd)
    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)
    private val colorSurfaceVariant = context.resolveThemedColor(R.attr.colorClashSurfaceVariant)
    private val colorCardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    private val colorOnSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    private val colorTextSecondary = context.resolveThemedColor(R.attr.colorClashTextSecondary)

    private var appBackground: AppBackground = AppBackground.Default
    private var isNightTheme: Boolean = false
    private var backgroundVersion: Long = 0L

    var profiles: List<Profile> = emptyList()
    val states = ProfilePageState()

    init {
        val uiStore = UiStore(context)
        appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        isNightTheme = AppBackgroundManager.isNightTheme(context, uiStore)
        backgroundVersion = uiStore.appBackgroundVersion
    }

    /**
     * 刷新配置列表卡片的背景材质（默认纯色描边卡片或晶透液态玻璃卡片）。
     */
    fun refreshBackground(uiStore: UiStore) {
        appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        isNightTheme = AppBackgroundManager.isNightTheme(context, uiStore)
        backgroundVersion = uiStore.appBackgroundVersion
        notifyDataSetChanged()
    }

    fun updateElapsed() {
        currentTime.update()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(
            AdapterProfileBinding
                .inflate(context.layoutInflater, parent, false)
                .also { it.currentTime = currentTime }
        )
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val current = profiles[position]
        val binding = holder.binding

        // 完整刷新数据绑定与点击回调，确保切换激活态或全局背景时所有视觉元素即时同步
        binding.profile = current
        binding.setClicked {
            onClicked(current)
        }
        binding.setMenu {
            onMenuClicked(current)
        }

        applyCardSurface(binding, current.active)
        applyIconBadge(binding, current.active)
        applyActivePill(binding, current.active)
        applyMenuButton(binding, current.active)
        applySubscriptionSection(binding, current)

        binding.executePendingBindings()
    }

    override fun getItemCount(): Int {
        return profiles.size
    }

    /**
     * 为配置卡片根视图设置晶透液态玻璃或默认主题描边材质，激活项叠加主题色菲涅尔流光高亮边。
     */
    private fun applyCardSurface(binding: AdapterProfileBinding, active: Boolean) {
        if (appBackground.isCustomVisual) {
            val baseGlass = SoftGlassDrawable(
                hostView = binding.rootView,
                cornerRadiusPx = cardRadiusPx,
                background = appBackground,
                isNight = isNightTheme,
                backgroundVersion = backgroundVersion,
            )
            binding.rootView.background = if (active) {
                LayerDrawable(
                    arrayOf(
                        baseGlass,
                        ActiveCardHighlightDrawable(
                            cornerRadiusPx = cardRadiusPx,
                            accentColor = colorPrimary,
                            isNight = isNightTheme,
                            density = density,
                        )
                    )
                )
            } else {
                baseGlass
            }
            return
        }

        // 默认背景下保持干净克制的现代卡片观感，激活项以主题色微染底色与描边明确区分
        val fillColor = if (active) {
            ColorUtils.blendARGB(colorSurface, colorPrimary, if (isNightTheme) 0.11f else 0.05f)
        } else {
            colorSurface
        }
        val strokeColor = if (active) {
            if (isNightTheme) ColorUtils.blendARGB(colorPrimary, Color.WHITE, 0.18f) else colorPrimary
        } else {
            colorCardBorder
        }
        val strokePx = if (active) {
            (density * 1.4f).roundToInt().coerceAtLeast(cardStrokeWidthPx)
        } else {
            cardStrokeWidthPx
        }

        binding.rootView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cardRadiusPx
            setColor(fillColor)
            setStroke(strokePx, strokeColor)
        }
    }

    /**
     * 渲染左侧 36dp iOS 26 连续圆角 Squircle 徽章：激活态为高光主题色勾标，未激活态为柔和中性文档标。
     */
    private fun applyIconBadge(binding: AdapterProfileBinding, active: Boolean) {
        if (active) {
            binding.iconBadge.background = ActiveAccentSquircleDrawable(
                startColor = colorHeroStart,
                endColor = colorHeroEnd,
                isNight = isNightTheme,
                density = density,
            )
            binding.iconView.setImageResource(R.drawable.ic_ios_checkmark)
            ImageViewCompat.setImageTintList(binding.iconView, ColorStateList.valueOf(colorOnPrimary))
        } else {
            binding.iconView.setImageResource(R.drawable.ic_outline_article)
            IosIconBadgeDrawable.applyToBadge(
                badgeContainer = binding.iconBadge,
                iconView = binding.iconView,
                tone = IosIconBadgeDrawable.Tone.Neutral,
                isNight = isNightTheme,
            )
        }
    }

    /**
     * 为激活态“使用中”行内小胶囊应用半透明主题色液态玻璃底与高对比文字色。
     */
    private fun applyActivePill(binding: AdapterProfileBinding, active: Boolean) {
        if (!active) return

        val fillAlpha = if (isNightTheme) 62 else 36
        val strokeAlpha = if (isNightTheme) 120 else 72
        val pillTint = if (isNightTheme) {
            ColorUtils.blendARGB(colorPrimary, Color.WHITE, 0.14f)
        } else {
            colorPrimary
        }

        binding.activeBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = density * 10f
            setColor(ColorUtils.setAlphaComponent(pillTint, fillAlpha))
            setStroke((density * 0.85f).roundToInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(pillTint, strokeAlpha))
        }
        binding.activeBadge.setTextColor(colorOnPrimaryContainer)
    }

    /**
     * 渲染右侧独立的 32dp 圆形磨砂玻璃“⋯”菜单按钮。
     */
    private fun applyMenuButton(binding: AdapterProfileBinding, active: Boolean) {
        binding.menuView.background = CardMenuCircleDrawable(
            isCustomVisual = appBackground.isCustomVisual,
            isNight = isNightTheme,
            active = active,
            accentColor = colorPrimary,
            surfaceVariantColor = colorSurfaceVariant,
            borderColor = colorCardBorder,
            density = density,
        )

        val iconTint = if (isNightTheme) {
            ColorUtils.blendARGB(colorTextSecondary, colorOnSurface, 0.42f)
        } else {
            colorTextSecondary
        }
        ImageViewCompat.setImageTintList(binding.menuIcon, ColorStateList.valueOf(iconTint))
    }

    /**
     * 渲染卡片底部的订阅已用流量、总流量、到期时间及线性细进度条；无订阅信息时整块隐藏。
     */
    private fun applySubscriptionSection(binding: AdapterProfileBinding, profile: Profile) {
        val usedBytes = (profile.upload + profile.download).coerceAtLeast(0L)
        val hasTotal = profile.total > 1L
        val hasUsed = usedBytes > 1L
        val hasExpire = profile.expire > 0L

        if (!hasTotal && !hasUsed && !hasExpire) {
            binding.subscriptionSection.visibility = View.GONE
            return
        }

        binding.subscriptionSection.visibility = View.VISIBLE

        val showTrafficText = hasTotal || hasUsed
        if (showTrafficText) {
            binding.trafficView.visibility = View.VISIBLE
            binding.trafficView.text = buildStyledTrafficText(usedBytes, profile.total, hasTotal)
        } else {
            binding.trafficView.visibility = View.GONE
        }

        if (hasExpire) {
            // 兼容秒级与毫秒级时间戳，统一格式化为简洁日期
            val expireMillis = if (profile.expire < 10_000_000_000L) {
                profile.expire * 1000L
            } else {
                profile.expire
            }
            val dateText = Date(expireMillis).format(context, includeDate = true, includeTime = false)
            binding.expireView.visibility = View.VISIBLE
            binding.expireView.text = context.getString(R.string.profile_expire_date, dateText)

            val lp = binding.expireView.layoutParams as? ViewGroup.MarginLayoutParams
            val targetMarginStart = if (showTrafficText) expireMarginStartPx else 0
            if (lp != null && lp.marginStart != targetMarginStart) {
                lp.marginStart = targetMarginStart
                binding.expireView.layoutParams = lp
            }
        } else {
            binding.expireView.visibility = View.GONE
        }

        if (hasTotal) {
            val progressValue = ((usedBytes.toDouble() / profile.total.toDouble()) * 1000.0)
                .toInt()
                .coerceIn(0, 1000)
            binding.trafficProgress.visibility = View.VISIBLE
            binding.trafficProgress.progress = progressValue

            val trackColor = when {
                !appBackground.isCustomVisual -> colorSurfaceVariant
                isNightTheme -> Color.argb(42, 255, 255, 255)
                profile.active -> ColorUtils.setAlphaComponent(colorPrimary, 34)
                else -> Color.argb(26, 0, 0, 0)
            }
            val indicatorColor = when {
                profile.active && isNightTheme -> ColorUtils.blendARGB(colorPrimary, Color.WHITE, 0.24f)
                !profile.active && appBackground.isCustomVisual ->
                    ColorUtils.setAlphaComponent(colorPrimary, if (isNightTheme) 196 else 220)
                else -> colorPrimary
            }
            binding.trafficProgress.trackColor = trackColor
            binding.trafficProgress.setIndicatorColor(indicatorColor)
        } else {
            binding.trafficProgress.visibility = View.GONE
        }
    }

    /**
     * 将已用流量数值以粗体主色突出，辅助前缀与总量保持次级色，贴合晶透信息层级。
     */
    private fun buildStyledTrafficText(usedBytes: Long, totalBytes: Long, hasTotal: Boolean): CharSequence {
        val usedText = usedBytes.toBytesString()
        val fullText = if (hasTotal) {
            context.getString(R.string.profile_traffic_used_of_total, usedText, totalBytes.toBytesString())
        } else {
            context.getString(R.string.profile_traffic_used_only, usedText)
        }

        val startIndex = fullText.indexOf(usedText)
        if (startIndex < 0) return fullText

        return SpannableStringBuilder(fullText).apply {
            val endIndex = startIndex + usedText.length
            setSpan(StyleSpan(Typeface.BOLD), startIndex, endIndex, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(colorOnSurface), startIndex, endIndex, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /**
     * 激活配置卡片叠加在 SoftGlassDrawable 之上的主题色聚焦流光与菲涅尔高亮描边 Drawable。
     */
    private class ActiveCardHighlightDrawable(
        private val cornerRadiusPx: Float,
        private val accentColor: Int,
        private val isNight: Boolean,
        private val density: Float,
    ) : Drawable() {
        private val outerStrokePx = density * 1.45f
        private val innerGlowStrokePx = density * 3.2f

        private val cardRect = RectF()
        private val innerGlowRect = RectF()
        private val outerRimRect = RectF()
        private val clipPath = Path()

        private val washPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val innerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = innerGlowStrokePx
        }
        private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = outerStrokePx
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()
            val w = (r - l).coerceAtLeast(1f)
            val h = (b - t).coerceAtLeast(1f)

            cardRect.set(l, t, r, b)
            val halfOuter = outerStrokePx * 0.5f
            outerRimRect.set(l + halfOuter, t + halfOuter, r - halfOuter, b - halfOuter)

            val innerInset = density * 1.9f
            innerGlowRect.set(l + innerInset, t + innerInset, r - innerInset, b - innerInset)

            clipPath.reset()
            clipPath.addRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

            val brightAccent = ColorUtils.blendARGB(accentColor, Color.WHITE, if (isNight) 0.36f else 0.24f)
            washPaint.shader = LinearGradient(
                l, t, r, b,
                intArrayOf(
                    ColorUtils.setAlphaComponent(brightAccent, if (isNight) 38 else 26),
                    ColorUtils.setAlphaComponent(accentColor, if (isNight) 18 else 10),
                    ColorUtils.setAlphaComponent(brightAccent, if (isNight) 30 else 18),
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )

            spotPaint.shader = RadialGradient(
                l + w * 0.16f,
                t + h * 0.24f,
                max(w * 0.52f, h * 0.95f),
                ColorUtils.setAlphaComponent(brightAccent, if (isNight) 46 else 28),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )

            innerGlowPaint.color = ColorUtils.setAlphaComponent(brightAccent, if (isNight) 52 else 28)

            val rimTop = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(accentColor, Color.WHITE, if (isNight) 0.50f else 0.32f),
                if (isNight) 224 else 178
            )
            val rimMid = ColorUtils.setAlphaComponent(accentColor, if (isNight) 138 else 112)
            val rimBottom = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(accentColor, Color.WHITE, if (isNight) 0.36f else 0.22f),
                if (isNight) 198 else 156
            )
            outerRimPaint.shader = LinearGradient(
                l, t, r, b,
                intArrayOf(rimTop, rimMid, rimBottom),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return

            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, washPaint)
            canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, spotPaint)
            val innerRadius = (cornerRadiusPx - density * 1.9f).coerceAtLeast(2f)
            canvas.drawRoundRect(innerGlowRect, innerRadius, innerRadius, innerGlowPaint)
            canvas.restore()

            canvas.drawRoundRect(outerRimRect, cornerRadiusPx, cornerRadiusPx, outerRimPaint)
        }

        override fun setAlpha(alpha: Int) {
            washPaint.alpha = alpha
            spotPaint.alpha = alpha
            innerGlowPaint.alpha = alpha
            outerRimPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            washPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * 激活配置卡片左侧 36dp 饱满宝石光泽 iOS 26 连续圆角（Squircle）主题色徽章。
     */
    private class ActiveAccentSquircleDrawable(
        private val startColor: Int,
        private val endColor: Int,
        private val isNight: Boolean,
        private val density: Float,
    ) : Drawable() {
        private val rimWidthPx = density * 1.05f
        private val badgeRect = RectF()
        private val rimRect = RectF()
        private val domeRect = RectF()
        private val badgePath = Path()
        private val rimPath = Path()

        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = rimWidthPx
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()
            val w = (r - l).coerceAtLeast(1f)
            val h = (b - t).coerceAtLeast(1f)
            val minSide = min(w, h)

            badgeRect.set(l, t, r, b)
            val halfRim = rimWidthPx * 0.5f
            rimRect.set(l + halfRim, t + halfRim, r - halfRim, b - halfRim)
            domeRect.set(l + minSide * 0.08f, t + density * 0.8f, r - minSide * 0.08f, t + h * 0.48f)

            val corner = minSide * 0.285f
            badgePath.reset()
            rimPath.reset()
            buildSquirclePath(badgePath, badgeRect, corner)
            buildSquirclePath(rimPath, rimRect, (corner - halfRim).coerceAtLeast(2f))

            val topTint = ColorUtils.blendARGB(startColor, Color.WHITE, if (isNight) 0.14f else 0.08f)
            bodyPaint.shader = LinearGradient(l, t, r, b, topTint, endColor, Shader.TileMode.CLAMP)

            spotPaint.shader = RadialGradient(
                l + w * 0.26f,
                t + h * 0.20f,
                minSide * 0.72f,
                Color.argb(if (isNight) 68 else 88, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            domePaint.shader = LinearGradient(
                0f, domeRect.top, 0f, domeRect.bottom,
                Color.argb(if (isNight) 64 else 94, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            rimPaint.shader = LinearGradient(
                l, t, r, b,
                intArrayOf(
                    Color.argb(215, 255, 255, 255),
                    Color.argb(70, 255, 255, 255),
                    Color.argb(156, 255, 255, 255),
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return
            canvas.save()
            canvas.clipPath(badgePath)
            canvas.drawPath(badgePath, bodyPaint)
            canvas.drawPath(badgePath, spotPaint)
            canvas.drawRoundRect(domeRect, domeRect.height() * 0.6f, domeRect.height() * 0.6f, domePaint)
            canvas.restore()

            canvas.drawPath(rimPath, rimPaint)
        }

        override fun setAlpha(alpha: Int) {
            bodyPaint.alpha = alpha
            spotPaint.alpha = alpha
            domePaint.alpha = alpha
            rimPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bodyPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * 卡片右上角独立的 32dp 圆形磨砂液态玻璃“⋯”菜单按钮背景。
     */
    private class CardMenuCircleDrawable(
        private val isCustomVisual: Boolean,
        private val isNight: Boolean,
        private val active: Boolean,
        private val accentColor: Int,
        private val surfaceVariantColor: Int,
        private val borderColor: Int,
        private val density: Float,
    ) : Drawable() {
        private val rimWidthPx = density * 1.0f
        private val circleRect = RectF()
        private val rimRect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = rimWidthPx
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()
            circleRect.set(l, t, r, b)
            val half = rimWidthPx * 0.5f
            rimRect.set(l + half, t + half, r - half, b - half)

            if (!isCustomVisual) {
                val defaultFill = if (active) {
                    ColorUtils.blendARGB(surfaceVariantColor, accentColor, if (isNight) 0.14f else 0.08f)
                } else {
                    surfaceVariantColor
                }
                fillPaint.shader = null
                fillPaint.color = ColorUtils.setAlphaComponent(defaultFill, if (isNight) 220 else 204)
                rimPaint.shader = null
                rimPaint.color = ColorUtils.setAlphaComponent(borderColor, if (isNight) 190 else 170)
                return
            }

            if (isNight) {
                val baseTop = if (active) {
                    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accentColor, 0.25f), 42)
                } else {
                    Color.argb(34, 255, 255, 255)
                }
                val baseBottom = Color.argb(18, 255, 255, 255)
                fillPaint.shader = LinearGradient(l, t, l, b, baseTop, baseBottom, Shader.TileMode.CLAMP)
                rimPaint.shader = LinearGradient(
                    l, t, r, b,
                    intArrayOf(
                        Color.argb(122, 255, 255, 255),
                        ColorUtils.setAlphaComponent(accentColor, if (active) 76 else 32),
                        Color.argb(84, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                val baseTop = Color.argb(176, 255, 255, 255)
                val baseBottom = if (active) {
                    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, accentColor, 0.12f), 124)
                } else {
                    Color.argb(114, 244, 248, 247)
                }
                fillPaint.shader = LinearGradient(l, t, l, b, baseTop, baseBottom, Shader.TileMode.CLAMP)
                rimPaint.shader = LinearGradient(
                    l, t, r, b,
                    intArrayOf(
                        Color.argb(236, 255, 255, 255),
                        Color.argb(34, 0, 0, 0),
                        Color.argb(172, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return
            canvas.drawOval(circleRect, fillPaint)
            canvas.drawOval(rimRect, rimPaint)
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            rimPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        /**
         * 返回配置类型的本地化友好名称（如“URL 订阅”/“本地文件”）。
         */
        @JvmStatic
        fun formatProfileType(context: Context, type: Profile.Type): String {
            return when (type) {
                Profile.Type.Url -> context.getString(R.string.profile_type_url_subscription)
                Profile.Type.File -> context.getString(R.string.profile_type_local_file)
                Profile.Type.External -> context.getString(R.string.profile_type_external)
            }
        }

        /**
         * 组合配置类型与距上次更新的相对时间（供 XML DataBinding 绑定 ObservableCurrentTime 自动刷新）。
         */
        @JvmStatic
        fun formatSubtitle(context: Context, profile: Profile?, currentTimeMillis: Long): String {
            if (profile == null) return ""

            val typeLabel = formatProfileType(context, profile.type)
            if (profile.pending) {
                return context.getString(R.string.format_type_unsaved, typeLabel)
            }
            if (profile.updatedAt <= 0L) {
                return typeLabel
            }

            val diff = (currentTimeMillis - profile.updatedAt).coerceAtLeast(0L)
            val updatedText = if (diff < 60_000L) {
                context.getString(R.string.profile_updated_recently)
            } else {
                context.getString(
                    R.string.profile_format_updated_ago,
                    diff.elapsedIntervalString(context)
                )
            }
            return "$typeLabel · $updatedText"
        }

        /**
         * 使用 4 段对称三次贝塞尔曲线构建苹果连续圆角（Squircle）路径。
         */
        internal fun buildSquirclePath(path: Path, rect: RectF, radius: Float) {
            val l = rect.left
            val t = rect.top
            val r = rect.right
            val b = rect.bottom
            val maxR = min(rect.width(), rect.height()) * 0.5f
            val corner = radius.coerceIn(0f, maxR)

            val lead = (corner * 1.28f).coerceAtMost(maxR)
            val handle = corner * 0.56f

            path.moveTo(l + lead, t)
            path.lineTo(r - lead, t)
            path.cubicTo(r - handle, t, r, t + handle, r, t + lead)
            path.lineTo(r, b - lead)
            path.cubicTo(r, b - handle, r - handle, b, r - lead, b)
            path.lineTo(l + lead, b)
            path.cubicTo(l + handle, b, l, b - handle, l, b - lead)
            path.lineTo(l, t + lead)
            path.cubicTo(l, t + handle, l + handle, t, l + lead, t)
            path.close()
        }
    }
}
