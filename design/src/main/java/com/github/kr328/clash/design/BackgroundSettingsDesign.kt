package com.github.kr328.clash.design

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.common.compat.getColorCompat
import com.github.kr328.clash.design.databinding.DesignBackgroundSettingsBinding
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.applyFrom
import com.github.kr328.clash.design.util.bindAppBarElevation
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.root
import com.github.kr328.clash.design.view.SoftGlassDrawable
import com.google.android.material.card.MaterialCardView

/**
 * 背景设置页面设计：顶部实时预览主界面卡片与底栏的柔光玻璃效果，下方提供默认、6 套预设与相册图片双列选择网格。
 */
class BackgroundSettingsDesign(
    context: Context,
    private val uiStore: UiStore,
) : Design<BackgroundSettingsDesign.Request>(context) {
    sealed class Request {
        data class SelectPreset(val background: AppBackground) : Request()
        object PickCustomImage : Request()
    }

    private data class OptionHolder(
        val background: AppBackground,
        val card: MaterialCardView,
        val swatchImage: ImageView,
        val miniCards: View,
        val miniBarTop: View,
        val miniBarBottom: View,
        val emptyPhotoHint: View,
        val selectedBadge: View,
        val titleView: TextView,
    )

    private val binding = DesignBackgroundSettingsBinding
        .inflate(context.layoutInflater, context.root, false)

    private val colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)
    private val colorCardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    private val colorWindowBg = context.resolveThemedColor(android.R.attr.windowBackground)
    private val colorPrimaryContainer = context.resolveThemedColor(R.attr.colorClashPrimaryContainer)
    private val colorHeroStart = context.resolveThemedColor(R.attr.colorClashHeroStart)
    private val colorHeroEnd = context.resolveThemedColor(R.attr.colorClashHeroEnd)
    private val colorDelayFast = context.getColorCompat(R.color.color_delay_fast)
    private val normalStrokePx = context.getPixels(R.dimen.card_stroke_width)
    private val selectedStrokePx = (context.resources.displayMetrics.density * 2.5f).toInt().coerceAtLeast(2)
    private val density = context.resources.displayMetrics.density

    private val optionHolders = mutableListOf<OptionHolder>()

    override val root: View
        get() = binding.root

    fun requestPickImage() {
        requests.trySend(Request.PickCustomImage)
    }

    /**
     * 按当前已选背景与日夜主题刷新顶部预览舞台、全部选项缩略图与选中态。
     */
    fun refreshState() {
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)
        val activeBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val version = uiStore.appBackgroundVersion
        val hasCustomPhoto = AppBackgroundManager.hasCustomImage(context)

        binding.changePhotoButton.visibility = if (hasCustomPhoto) View.VISIBLE else View.GONE

        renderPreviewStage(activeBackground, isNight, version)

        for (holder in optionHolders) {
            renderOptionCard(holder, activeBackground, isNight, version, hasCustomPhoto)
        }
    }

    private fun renderPreviewStage(
        activeBackground: AppBackground,
        isNight: Boolean,
        version: Long,
    ) {
        val backdrop = AppBackgroundManager.createBackdropDrawable(
            context = context,
            background = activeBackground,
            isNight = isNight,
            frostedForTextPage = false,
            version = version,
        )
        if (backdrop != null) {
            binding.previewBackdropView.setImageDrawable(backdrop)
            binding.previewStageCard.setCardBackgroundColor(Color.TRANSPARENT)
        } else {
            binding.previewBackdropView.setImageDrawable(null)
            binding.previewStageCard.setCardBackgroundColor(colorWindowBg)
        }

        // 预览里的运行状态大卡：自定义背景时同步展示宝石透光液态玻璃
        if (activeBackground.isCustomVisual) {
            binding.previewHeroCard.setCardBackgroundColor(Color.TRANSPARENT)
            binding.previewHeroContainer.background = SoftGlassDrawable.JewelGlassDrawable(
                cornerRadiusPx = density * 16f,
                startColor = colorHeroStart,
                endColor = colorHeroEnd,
                isNight = isNight,
                density = density,
            )
        } else {
            binding.previewHeroCard.setCardBackgroundColor(colorHeroStart)
            binding.previewHeroContainer.background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(colorHeroStart, colorHeroEnd)
            ).apply {
                cornerRadius = density * 16f
            }
        }

        // 预览里的节点卡随背景切换原版卡片 / iOS 液态玻璃卡片
        SoftGlassDrawable.applyToMaterialCard(
            card = binding.previewNodeCard,
            cornerRadiusPx = density * 16f,
            background = activeBackground,
            isNight = isNight,
            version = version,
            defaultSurfaceColor = colorSurface,
            defaultBorderColor = colorCardBorder,
            defaultStrokeWidthPx = normalStrokePx,
        )

        // 预览里的迷你悬浮底栏始终呈现 iOS 液态玻璃风格
        val navPreviewBg = if (activeBackground.isCustomVisual) activeBackground else AppBackground.MintMist
        SoftGlassDrawable.applyToMaterialCard(
            card = binding.previewNavCard,
            cornerRadiusPx = density * 17f,
            background = navPreviewBg,
            isNight = isNight,
            version = version,
            defaultSurfaceColor = colorSurface,
            defaultBorderColor = colorCardBorder,
            defaultStrokeWidthPx = normalStrokePx,
        )
    }

    private fun renderOptionCard(
        holder: OptionHolder,
        activeBackground: AppBackground,
        isNight: Boolean,
        version: Long,
        hasCustomPhoto: Boolean,
    ) {
        val isSelected = holder.background == activeBackground
        holder.selectedBadge.visibility = if (isSelected) View.VISIBLE else View.GONE
        holder.titleView.setText(holder.background.titleRes)
        holder.titleView.setTextColor(
            if (isSelected) colorPrimary else context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
        )

        // 外层选项卡片在非默认背景时也呈现柔和玻璃感，并突出当前选中高亮描边
        if (activeBackground.isCustomVisual) {
            SoftGlassDrawable.applyToMaterialCard(
                card = holder.card,
                cornerRadiusPx = density * 18f,
                background = activeBackground,
                isNight = isNight,
                version = version,
                defaultSurfaceColor = colorSurface,
                defaultBorderColor = colorCardBorder,
                defaultStrokeWidthPx = normalStrokePx,
            )
            if (isSelected) {
                holder.card.strokeColor = colorPrimary
                holder.card.strokeWidth = selectedStrokePx
            }
        } else {
            SoftGlassDrawable.applyToMaterialCard(
                card = holder.card,
                cornerRadiusPx = density * 18f,
                background = AppBackground.Default,
                isNight = isNight,
                version = version,
                defaultSurfaceColor = colorSurface,
                defaultBorderColor = if (isSelected) colorPrimary else colorCardBorder,
                defaultStrokeWidthPx = if (isSelected) selectedStrokePx else normalStrokePx,
            )
        }

        // 渲染每一张选项卡片内部的缩略背景与迷你玻璃卡片剪影
        if (holder.background == AppBackground.CustomImage) {
            val rawBitmap = if (hasCustomPhoto) {
                AppBackgroundManager.getRawCustomBitmap(context, version)
            } else {
                null
            }
            if (rawBitmap != null) {
                holder.emptyPhotoHint.visibility = View.GONE
                holder.miniCards.visibility = View.VISIBLE
                holder.swatchImage.setImageDrawable(
                    AppBackgroundManager.createBackdropDrawable(
                        context = context,
                        background = AppBackground.CustomImage,
                        isNight = isNight,
                        frostedForTextPage = false,
                        version = version,
                    )
                )
            } else {
                holder.emptyPhotoHint.visibility = View.VISIBLE
                holder.miniCards.visibility = View.GONE
                holder.swatchImage.setImageDrawable(null)
            }
        } else if (holder.background == AppBackground.Default) {
            holder.emptyPhotoHint.visibility = View.GONE
            holder.miniCards.visibility = View.VISIBLE
            holder.swatchImage.setImageDrawable(
                GradientDrawable().apply {
                    setColor(colorWindowBg)
                }
            )
        } else {
            holder.emptyPhotoHint.visibility = View.GONE
            holder.miniCards.visibility = View.VISIBLE
            holder.swatchImage.setImageDrawable(
                AppBackgroundManager.createBackdropDrawable(
                    context = context,
                    background = holder.background,
                    isNight = isNight,
                    frostedForTextPage = false,
                    version = version,
                )
            )
        }

        // 根据该选项自身风格绘制迷你玻璃卡片剪影
        val miniGlass = if (holder.background == AppBackground.Default) {
            if (isNight) Color.argb(235, 22, 32, 31) else Color.argb(245, 255, 255, 255)
        } else {
            SoftGlassDrawable.resolveGlassPalette(holder.background, isNight).fillTop
        }
        val miniStroke = if (holder.background == AppBackground.Default) {
            colorCardBorder
        } else {
            SoftGlassDrawable.resolveGlassPalette(holder.background, isNight).rimTop
        }

        holder.miniBarTop.background = GradientDrawable().apply {
            cornerRadius = density * 6f
            setColor(miniGlass)
            setStroke((density * 0.8f).toInt().coerceAtLeast(1), miniStroke)
        }
        holder.miniBarBottom.background = GradientDrawable().apply {
            cornerRadius = density * 7f
            setColor(miniGlass)
            setStroke((density * 0.8f).toInt().coerceAtLeast(1), miniStroke)
        }
    }

    private fun buildOptionsGrid() {
        val options = AppBackground.values().toList()
        val gapPx = (density * 12f).toInt()
        binding.optionsGridContainer.removeAllViews()
        optionHolders.clear()

        var index = 0
        while (index < options.size) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index > 0) {
                        topMargin = gapPx
                    }
                }
            }

            for (col in 0 until 2) {
                val itemIndex = index + col
                if (itemIndex >= options.size) {
                    val spacer = View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                            marginStart = gapPx / 2
                        }
                    }
                    row.addView(spacer)
                    continue
                }

                val option = options[itemIndex]
                val itemView = context.layoutInflater.inflate(
                    R.layout.item_background_option,
                    row,
                    false
                ) as MaterialCardView

                itemView.layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    if (col == 0) marginEnd = gapPx / 2 else marginStart = gapPx / 2
                }

                val holder = OptionHolder(
                    background = option,
                    card = itemView,
                    swatchImage = itemView.findViewById(R.id.swatch_image),
                    miniCards = itemView.findViewById(R.id.swatch_mini_cards),
                    miniBarTop = itemView.findViewById(R.id.swatch_mini_bar_top),
                    miniBarBottom = itemView.findViewById(R.id.swatch_mini_bar_bottom),
                    emptyPhotoHint = itemView.findViewById(R.id.swatch_empty_photo_hint),
                    selectedBadge = itemView.findViewById(R.id.selected_badge),
                    titleView = itemView.findViewById(R.id.option_title),
                )

                itemView.setOnClickListener {
                    handleOptionClick(option)
                }

                row.addView(itemView)
                optionHolders.add(holder)
            }

            binding.optionsGridContainer.addView(row)
            index += 2
        }
    }

    private fun handleOptionClick(option: AppBackground) {
        if (option == AppBackground.CustomImage) {
            val hasPhoto = AppBackgroundManager.hasCustomImage(context)
            val current = AppBackgroundManager.getEffectiveBackground(context, uiStore)
            if (!hasPhoto || current == AppBackground.CustomImage) {
                requests.trySend(Request.PickCustomImage)
            } else {
                requests.trySend(Request.SelectPreset(AppBackground.CustomImage))
            }
            return
        }

        requests.trySend(Request.SelectPreset(option))
    }

    init {
        binding.self = this

        binding.activityBarLayout.applyFrom(context)
        binding.scrollRoot.bindAppBarElevation(binding.activityBarLayout)

        // 预览里的 Hero 渐变卡与薄荷青延迟徽章、导航高亮胶囊保持与首页一致的配色语言
        binding.previewHeroContainer.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(colorHeroStart, colorHeroEnd)
        ).apply {
            cornerRadius = density * 16f
        }
        binding.previewDelayBadge.background = GradientDrawable().apply {
            cornerRadius = density * 8f
            setColor(ColorUtils.setAlphaComponent(colorDelayFast, 36))
        }
        binding.previewNavPillActive.background = GradientDrawable().apply {
            cornerRadius = density * 10f
            setColor(colorPrimaryContainer)
        }

        buildOptionsGrid()
        refreshState()
    }
}
