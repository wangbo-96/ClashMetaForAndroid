package com.github.kr328.clash.design

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.widget.ImageViewCompat
import com.github.kr328.clash.common.compat.getColorCompat
import com.github.kr328.clash.design.adapter.ProfileAdapter
import com.github.kr328.clash.design.databinding.DesignProfilesBinding
import com.github.kr328.clash.design.databinding.DialogProfileQrCodeBinding
import com.github.kr328.clash.design.databinding.DialogProfilesMenuBinding
import com.github.kr328.clash.design.dialog.AppBottomSheetDialog
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.*
import com.github.kr328.clash.design.view.IosIconBadgeDrawable
import com.github.kr328.clash.design.view.SoftGlassDrawable
import com.github.kr328.clash.service.model.Profile
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 配置文件列表界面设计，支持独立 ProfilesActivity 与主壳内嵌两种模式。
 * 统一采用方案一（晶透悬浮态）液态玻璃顶栏按钮、聚焦配置卡片与悬浮操作面板。
 */
class ProfilesDesign(
    context: Context,
    val embeddedInMain: Boolean = false,
) : Design<ProfilesDesign.Request>(context) {
    sealed class Request {
        object UpdateAll : Request()
        object Create : Request()
        data class Active(val profile: Profile) : Request()
        data class Update(val profile: Profile) : Request()
        data class Edit(val profile: Profile) : Request()
        data class Duplicate(val profile: Profile) : Request()
        data class ShareQrCode(val profile: Profile) : Request()
        data class Delete(val profile: Profile) : Request()
    }

    private val binding = DesignProfilesBinding
        .inflate(context.layoutInflater, context.root, false)
    private val adapter = ProfileAdapter(context, this::requestActive, this::showMenu)

    private val density = context.resources.displayMetrics.density
    private val headerButtonRadiusPx = density * 18f
    private val sheetCornerRadiusPx = density * 24f
    private val cardStrokeWidthPx = context.getPixels(R.dimen.card_stroke_width)
    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)
    private val colorCardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    private val colorErrorLight = context.getColorCompat(R.color.color_error)

    /**
     * 嵌入主壳时在列表底部预留悬浮导航栏避让高度；独立页面模式为 0。
     */
    val bottomClearance: Float = if (embeddedInMain) {
        context.getPixels(R.dimen.main_bottom_nav_clearance).toFloat()
    } else {
        0f
    }

    private var allUpdating: Boolean
        get() = adapter.states.allUpdating
        set(value) {
            adapter.states.allUpdating = value
        }
    private val rotateAnimation: Animation = AnimationUtils.loadAnimation(context, R.anim.rotate_infinite)

    override val root: View
        get() = binding.root

    suspend fun patchProfiles(profiles: List<Profile>) {
        adapter.apply {
            patchDataSet(this::profiles, profiles, id = { it.uuid })
        }

        val updatable = withContext(Dispatchers.Default) {
            profiles.any { it.imported && it.type != Profile.Type.File }
        }

        withContext(Dispatchers.Main) {
            binding.updateButton.visibility = if (updatable) View.VISIBLE else View.GONE
            if (!updatable) {
                binding.updateView.clearAnimation()
            }
        }
    }

    suspend fun requestSave(profile: Profile) {
        showToast(R.string.active_unsaved_tips, ToastDuration.Long) {
            setAction(R.string.edit) {
                requests.trySend(Request.Edit(profile))
            }
        }
    }

    fun updateElapsed() {
        adapter.updateElapsed()
    }

    /**
     * 刷新配置页顶栏、圆形液态玻璃按钮与配置列表卡片的晶透玻璃外观。
     */
    fun refreshBackgroundStyle(uiStore: UiStore) {
        binding.activityBarLayout.refreshBackgroundStyle()
        applyHeaderButtonStyles(uiStore)
        adapter.refreshBackground(uiStore)
    }

    /**
     * 将配置文件列表平滑滚动回顶部。
     */
    fun scrollToTop() {
        val list = binding.mainList.recyclerList
        if ((list.adapter?.itemCount ?: 0) > 0) {
            list.smoothScrollToPosition(0)
        }
    }

    init {
        binding.self = this

        if (embeddedInMain) {
            binding.activityBarLayout.applyEmbedded(context.getString(R.string.profiles))
        } else {
            binding.activityBarLayout.applyFrom(context)
        }

        applyHeaderButtonStyles(UiStore(context))

        binding.mainList.recyclerList.also {
            it.bindAppBarElevation(binding.activityBarLayout)
            it.applyLinearAdapter(context, adapter)
            it.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                    if (dy != 0 && AppBackgroundManager.getEffectiveBackground(context) == AppBackground.CustomImage) {
                        recyclerView.invalidateChildren()
                    }
                }
            })
        }
    }

    /**
     * 为顶部全部更新、新建（以及独立页面返回键）应用 36dp 圆形液态玻璃悬浮按钮材质。
     */
    private fun applyHeaderButtonStyles(uiStore: UiStore) {
        val appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)
        val version = uiStore.appBackgroundVersion

        binding.updateButton.background = createHeaderCircleDrawable(
            hostView = binding.updateButton,
            appBackground = appBackground,
            isNight = isNight,
            version = version,
            wrapRipple = false,
        )
        binding.addButton.background = createHeaderCircleDrawable(
            hostView = binding.addButton,
            appBackground = appBackground,
            isNight = isNight,
            version = version,
            wrapRipple = false,
        )
        if (!embeddedInMain) {
            binding.activityBarCloseView.background = createHeaderCircleDrawable(
                hostView = binding.activityBarCloseView,
                appBackground = appBackground,
                isNight = isNight,
                version = version,
                wrapRipple = true,
            )
        }
    }

    private fun createHeaderCircleDrawable(
        hostView: View,
        appBackground: AppBackground,
        isNight: Boolean,
        version: Long,
        wrapRipple: Boolean,
    ): Drawable {
        val baseDrawable: Drawable = if (appBackground.isCustomVisual) {
            SoftGlassDrawable(
                hostView = hostView,
                cornerRadiusPx = headerButtonRadiusPx,
                background = appBackground,
                isNight = isNight,
                backgroundVersion = version,
            )
        } else {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(colorSurface)
                setStroke(cardStrokeWidthPx, colorCardBorder)
            }
        }

        if (!wrapRipple) return baseDrawable

        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        val rippleColor = if (isNight) Color.argb(52, 255, 255, 255) else Color.argb(32, 0, 0, 0)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), baseDrawable, mask)
    }

    private fun showMenu(profile: Profile) {
        val uiStore = UiStore(context)
        val appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)

        val dialog = AppBottomSheetDialog(context)
        val menuBinding = DialogProfilesMenuBinding
            .inflate(context.layoutInflater, dialog.window?.decorView as ViewGroup?, false)

        menuBinding.master = this
        menuBinding.self = dialog
        menuBinding.profile = profile

        val typeLabel = ProfileAdapter.formatProfileType(context, profile.type)
        menuBinding.sheetProfileSubtitle.text = when {
            profile.pending -> context.getString(R.string.format_type_unsaved, typeLabel)
            profile.active -> "$typeLabel · ${context.getString(R.string.profile_active_badge)}"
            else -> typeLabel
        }

        // 悬浮 24dp 液态玻璃主面板背景
        menuBinding.sheetPanel.background = createFloatingPanelDrawable(
            cornerRadiusPx = sheetCornerRadiusPx,
            appBackground = appBackground,
            isNight = isNight,
        )

        // 顶部柔和胶囊拖拽条
        menuBinding.sheetHandle.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = density * 2f
            setColor(
                if (isNight) Color.argb(72, 255, 255, 255) else Color.argb(48, 0, 0, 0)
            )
        }

        // 柔和半透明内分割线
        val dividerColor = if (!appBackground.isCustomVisual) {
            colorCardBorder
        } else if (isNight) {
            Color.argb(30, 255, 255, 255)
        } else {
            Color.argb(24, 0, 0, 0)
        }
        listOf(
            menuBinding.dividerHeader,
            menuBinding.dividerUpdate,
            menuBinding.dividerDuplicate,
            menuBinding.dividerShareQr,
            menuBinding.dividerDelete,
        ).forEach { it.setBackgroundColor(dividerColor) }

        // 4 项常规操作统一套用 34dp iOS 26 液态玻璃主题色 Squircle 图标徽章
        IosIconBadgeDrawable.applyToBadge(
            menuBinding.iconUpdateBadge,
            menuBinding.iconUpdate,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            menuBinding.iconEditBadge,
            menuBinding.iconEdit,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            menuBinding.iconDuplicateBadge,
            menuBinding.iconDuplicate,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            menuBinding.iconShareQrBadge,
            menuBinding.iconShareQr,
            IosIconBadgeDrawable.Tone.Primary,
            isNight,
        )

        // 删除操作采用高辨识度的红色玻璃 Squircle 徽章与红色文字
        val dangerColor = if (isNight) Color.rgb(248, 113, 113) else colorErrorLight
        menuBinding.iconDeleteBadge.background = DangerSquircleBadgeDrawable(
            dangerColor = dangerColor,
            isNight = isNight,
            density = density,
        )
        ImageViewCompat.setImageTintList(menuBinding.iconDelete, ColorStateList.valueOf(dangerColor))
        menuBinding.textDelete.setTextColor(dangerColor)

        menuBinding.executePendingBindings()
        dialog.setContentView(menuBinding.root)
        dialog.show()

        // 透明化系统默认底部表单外壳，呈现悬浮圆角液态玻璃卡片，同时保留系统底栏安全区 Insets
        dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
            setBackgroundColor(Color.TRANSPARENT)
            elevation = 0f
            setPaddingRelative(0, 0, 0, paddingBottom)
            setOnInsertsChangedListener { insets ->
                (layoutParams as? CoordinatorLayout.LayoutParams)?.also { params ->
                    val isLtr = ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_LTR
                    val leftMargin = if (isLtr) insets.start else insets.end
                    val rightMargin = if (isLtr) insets.end else insets.start
                    if (params.leftMargin != leftMargin || params.rightMargin != rightMargin) {
                        params.setMargins(leftMargin, 0, rightMargin, 0)
                        layoutParams = params
                    }
                    if (paddingTop != 0 || paddingBottom != insets.bottom) {
                        setPaddingRelative(0, 0, 0, insets.bottom)
                    }
                }
            }
        }
    }

    fun requestUpdateAll() {
        allUpdating = true
        changeUpdateAllButtonStatus()
        requests.trySend(Request.UpdateAll)
    }

    fun finishUpdateAll() {
        allUpdating = false
        changeUpdateAllButtonStatus()
    }

    fun requestCreate() {
        requests.trySend(Request.Create)
    }

    private fun requestActive(profile: Profile) {
        requests.trySend(Request.Active(profile))
    }

    fun requestUpdate(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Update(profile))

        dialog.dismiss()
    }

    fun requestEdit(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Edit(profile))

        dialog.dismiss()
    }

    fun requestDuplicate(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Duplicate(profile))

        dialog.dismiss()
    }

    fun requestDelete(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Delete(profile))

        dialog.dismiss()
    }

    fun requestShareQrCode(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.ShareQrCode(profile))

        dialog.dismiss()
    }

    suspend fun showProfileQrCode(profile: Profile) {
        if (profile.type != Profile.Type.Url || profile.source.isBlank()) return

        val bitmap = try {
            withContext(Dispatchers.Default) {
                val matrix = QRCodeWriter().encode(
                    profile.source, BarcodeFormat.QR_CODE, 768, 768,
                    mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
                )
                val pixels = IntArray(matrix.width * matrix.height) { index ->
                    if (matrix[index % matrix.width, index / matrix.width]) Color.BLACK else Color.WHITE
                }
                Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            }
        } catch (_: WriterException) {
            showToast(R.string.qr_code_generation_failed, ToastDuration.Long)
            return
        }

        withContext(Dispatchers.Main) {
            val qrBinding = DialogProfileQrCodeBinding.inflate(context.layoutInflater)
            qrBinding.qrCode.setImageBitmap(bitmap)
            val qrCornerRadius = density * 16f
            qrBinding.qrCode.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, qrCornerRadius)
                }
            }
            qrBinding.qrCode.clipToOutline = true

            val uiStore = UiStore(context)
            val appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
            val isNight = AppBackgroundManager.isNightTheme(context, uiStore)

            suspendCancellableCoroutine<Unit> { continuation ->
                val dialog = MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.share_qr_code)
                    .setView(qrBinding.root)
                    .setPositiveButton(R.string.close) { _, _ -> }
                    .setOnDismissListener {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    .show()

                val insetPx = (density * 16f).roundToInt()
                dialog.window?.setBackgroundDrawable(
                    InsetDrawable(
                        createFloatingPanelDrawable(
                            cornerRadiusPx = sheetCornerRadiusPx,
                            appBackground = appBackground,
                            isNight = isNight,
                        ),
                        insetPx,
                        0,
                        insetPx,
                        0
                    )
                )

                continuation.invokeOnCancellation { dialog.dismiss() }
            }
        }
    }

    private fun changeUpdateAllButtonStatus() {
        if (allUpdating) {
            binding.updateView.startAnimation(rotateAnimation)
        } else {
            binding.updateView.clearAnimation()
        }
    }

    /**
     * 构造底部菜单与弹窗共用的 24dp 悬浮圆角液态玻璃（或默认纯色描边）面板背景。
     */
    private fun createFloatingPanelDrawable(
        cornerRadiusPx: Float,
        appBackground: AppBackground,
        isNight: Boolean,
    ): Drawable {
        if (!appBackground.isCustomVisual) {
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerRadiusPx
                setColor(colorSurface)
                setStroke(cardStrokeWidthPx, colorCardBorder)
            }
        }

        val palette = SoftGlassDrawable.resolveGlassPalette(appBackground, isNight)
        return LiquidFloatingPanelDrawable(
            cornerRadiusPx = cornerRadiusPx,
            palette = palette,
            isNight = isNight,
            density = density,
        )
    }

    /**
     * 悬浮操作面板专用液态玻璃 Drawable：在弹窗暗化遮罩之上保持高通透度与高可读性，
     * 叠合主题色玻璃渐层、顶部弧面高光与双面菲涅尔反光描边。
     */
    private class LiquidFloatingPanelDrawable(
        private val cornerRadiusPx: Float,
        private val palette: SoftGlassDrawable.Companion.GlassPalette,
        private val isNight: Boolean,
        private val density: Float,
    ) : Drawable() {
        private val outerRimWidthPx = density * 1.15f
        private val cardRect = RectF()
        private val domeRect = RectF()
        private val outerRimRect = RectF()
        private val clipPath = Path()

        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = outerRimWidthPx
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
            val half = outerRimWidthPx * 0.5f
            outerRimRect.set(l + half, t + half, r - half, b - half)
            domeRect.set(
                l + density * 8f,
                t + density * 1.2f,
                r - density * 8f,
                t + min(h * 0.32f, density * 46f)
            )

            clipPath.reset()
            clipPath.addRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

            // 弹窗覆盖在半透明暗化背景之上，适当提高磨砂玻璃实感避免浅色模式发灰或暗色模式透底
            val topFill = elevateOpaque(palette.fillTop, if (isNight) 236 else 242)
            val midFill = elevateOpaque(palette.fillMid, if (isNight) 230 else 234)
            val bottomFill = elevateOpaque(palette.fillBottom, if (isNight) 238 else 240)
            bodyPaint.shader = LinearGradient(
                l, t, l, b,
                intArrayOf(topFill, midFill, bottomFill),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )

            spotPaint.shader = RadialGradient(
                l + w * 0.22f,
                t + min(h * 0.20f, density * 36f),
                max(w * 0.62f, h * 0.45f),
                palette.ambientSpot,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )

            domePaint.shader = LinearGradient(
                0f, domeRect.top, 0f, domeRect.bottom,
                palette.domeGlossTop,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )

            outerRimPaint.shader = LinearGradient(
                l, t, r, b,
                intArrayOf(palette.rimTop, palette.rimMid, palette.rimBottom),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return

            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, bodyPaint)
            canvas.drawRoundRect(cardRect, cornerRadiusPx, cornerRadiusPx, spotPaint)
            canvas.drawRoundRect(domeRect, cornerRadiusPx * 0.72f, cornerRadiusPx * 0.72f, domePaint)
            canvas.restore()

            canvas.drawRoundRect(outerRimRect, cornerRadiusPx, cornerRadiusPx, outerRimPaint)
        }

        private fun elevateOpaque(color: Int, targetAlpha: Int): Int {
            val blended = if (isNight) {
                ColorUtils.blendARGB(Color.rgb(16, 22, 22), ColorUtils.setAlphaComponent(color, 255), 0.72f)
            } else {
                ColorUtils.blendARGB(Color.WHITE, ColorUtils.setAlphaComponent(color, 255), 0.68f)
            }
            return ColorUtils.setAlphaComponent(blended, targetAlpha)
        }

        override fun setAlpha(alpha: Int) {
            bodyPaint.alpha = alpha
            spotPaint.alpha = alpha
            domePaint.alpha = alpha
            outerRimPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bodyPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * 底部菜单“删除”危险操作专用红调液态玻璃 Squircle 徽章，与常规 iOS 图标徽章保持几何与光泽一致。
     */
    private class DangerSquircleBadgeDrawable(
        private val dangerColor: Int,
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
            val h = (b - t).coerceAtLeast(1f)
            val minSide = min((r - l).coerceAtLeast(1f), h)

            badgeRect.set(l, t, r, b)
            val halfRim = rimWidthPx * 0.5f
            rimRect.set(l + halfRim, t + halfRim, r - halfRim, b - halfRim)
            domeRect.set(l + minSide * 0.08f, t + density * 0.8f, r - minSide * 0.08f, t + h * 0.48f)

            val corner = minSide * 0.285f
            badgePath.reset()
            rimPath.reset()
            ProfileAdapter.buildSquirclePath(badgePath, badgeRect, corner)
            ProfileAdapter.buildSquirclePath(rimPath, rimRect, (corner - halfRim).coerceAtLeast(2f))

            val topFill: Int
            val midFill: Int
            val bottomFill: Int
            if (isNight) {
                val base = Color.rgb(34, 24, 26)
                topFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, dangerColor, 0.34f), 204)
                midFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, dangerColor, 0.22f), 178)
                bottomFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, dangerColor, 0.28f), 196)
            } else {
                topFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, dangerColor, 0.14f), 232)
                midFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, dangerColor, 0.21f), 214)
                bottomFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(Color.WHITE, dangerColor, 0.17f), 226)
            }

            bodyPaint.shader = LinearGradient(
                l, t, l, b,
                intArrayOf(topFill, midFill, bottomFill),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            domePaint.shader = LinearGradient(
                0f, domeRect.top, 0f, domeRect.bottom,
                Color.argb(if (isNight) 42 else 128, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            rimPaint.shader = LinearGradient(
                l, t, r, b,
                intArrayOf(
                    if (isNight) ColorUtils.setAlphaComponent(ColorUtils.blendARGB(dangerColor, Color.WHITE, 0.55f), 152)
                    else Color.argb(242, 255, 255, 255),
                    ColorUtils.setAlphaComponent(dangerColor, if (isNight) 72 else 66),
                    if (isNight) ColorUtils.setAlphaComponent(ColorUtils.blendARGB(dangerColor, Color.WHITE, 0.35f), 112)
                    else ColorUtils.setAlphaComponent(ColorUtils.blendARGB(dangerColor, Color.WHITE, 0.72f), 196),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return
            canvas.save()
            canvas.clipPath(badgePath)
            canvas.drawPath(badgePath, bodyPaint)
            canvas.drawRoundRect(domeRect, domeRect.height() * 0.6f, domeRect.height() * 0.6f, domePaint)
            canvas.restore()

            canvas.drawPath(rimPath, rimPaint)
        }

        override fun setAlpha(alpha: Int) {
            bodyPaint.alpha = alpha
            domePaint.alpha = alpha
            rimPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bodyPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
