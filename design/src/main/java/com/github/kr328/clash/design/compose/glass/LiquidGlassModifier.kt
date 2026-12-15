package com.github.kr328.clash.design.compose.glass

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalClashColors
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.max
import kotlin.math.min

/**
 * 单个高通透液态玻璃表面的光学与材质参数配置（全应用统一零模糊，靠光学边缘折射、微色散与镜面高光呈现水晶通透质感）。
 */
@Immutable
data class LiquidGlassSpec(
    val refractionHeight: Dp = 15.dp,
    val refractionAmount: Dp = 30.dp,
    val depthEffect: Boolean = true,
    val chromaticAberration: Boolean = true,
    val surfaceAlphaScale: Float = 0.26f,
    val highlightWidth: Dp = 0.75.dp,
    val highlightAlpha: Float = 0.62f,
    val shadowRadius: Dp = 16.dp,
    val shadowAlpha: Float = 0.10f,
    val drawDomeGloss: Boolean = true,
    val drawInnerCaustic: Boolean = true,
    val drawFresnelRim: Boolean = true,
    val tintOverlay: Color = Color.Unspecified,
)

/**
 * 全应用统一的高通透零模糊液态玻璃材质预设（遵循“Chrome 实时光学折射 vs. 列表轻量纯绘制”分层预算）。
 */
object LiquidGlassSpecs {
    /** 首页及设置页少量固定大卡片（高通透清澈玻璃 + 光学边缘折射 + 细锐镜面边） */
    val Card = LiquidGlassSpec(
        refractionHeight = 15.dp,
        refractionAmount = 30.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.28f,
        highlightWidth = 0.75.dp,
        highlightAlpha = 0.60f,
        shadowRadius = 14.dp,
        shadowAlpha = 0.08f,
    )

    /** 顶部悬浮胶囊栏与底部悬浮液态导航栏（与 ClearLiquidBar 统一，纯透亮零模糊 + 细锐高光边） */
    val ClearLiquidBar = LiquidGlassSpec(
        refractionHeight = 16.dp,
        refractionAmount = 34.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.22f,
        highlightWidth = 0.75.dp,
        highlightAlpha = 0.58f,
        shadowRadius = 18.dp,
        shadowAlpha = 0.10f,
    )

    /** 经典名称别名，保持调用方兼容，同样采用纯透亮零模糊液态玻璃 */
    val ChromeBar = ClearLiquidBar

    /** 纯透亮无模糊液态控件（首页规则/全局/直连切换条） */
    val ClearLiquidControl = LiquidGlassSpec(
        refractionHeight = 13.dp,
        refractionAmount = 28.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.24f,
        highlightWidth = 0.75.dp,
        highlightAlpha = 0.58f,
        shadowRadius = 12.dp,
        shadowAlpha = 0.08f,
    )

    /** 悬浮圆形按钮与胶囊操作按钮（高通透零模糊 + 细锐高光边） */
    val FloatingButton = LiquidGlassSpec(
        refractionHeight = 12.dp,
        refractionAmount = 26.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.24f,
        highlightWidth = 0.75.dp,
        highlightAlpha = 0.60f,
        shadowRadius = 12.dp,
        shadowAlpha = 0.09f,
    )

    /** 液态玻璃悬浮 Toast 胶囊（高通透零模糊 + 边缘光学折射） */
    val Toast = LiquidGlassSpec(
        refractionHeight = 12.dp,
        refractionAmount = 28.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.30f,
        highlightWidth = 0.75.dp,
        highlightAlpha = 0.62f,
        shadowRadius = 18.dp,
        shadowAlpha = 0.12f,
    )

    /** 模态对话框 / BottomSheet / 悬浮菜单（与导航栏同级极高通透，配合加深背景遮罩保证文字清晰） */
    val Modal = LiquidGlassSpec(
        refractionHeight = 18.dp,
        refractionAmount = 36.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.26f,
        highlightWidth = 0.85.dp,
        highlightAlpha = 0.66f,
        shadowRadius = 24.dp,
        shadowAlpha = 0.18f,
    )

    /** 导航栏 / 模式条内层透镜液滴（零模糊、突出边缘折射与微色散） */
    val DropletLens = LiquidGlassSpec(
        refractionHeight = 11.dp,
        refractionAmount = 24.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.24f,
        highlightWidth = 0.70.dp,
        highlightAlpha = 0.56f,
        shadowRadius = 8.dp,
        shadowAlpha = 0.08f,
    )
}

/**
 * 为任意可组合项应用 ClashMetaForAndroid 高通透零模糊液态玻璃材质：
 * - [GlassRenderTier.FullRefraction]（API 33+）：`drawBackdrop` 仅执行 AGSL `lens` 光学边缘折射
 *   （零模糊、零发雾增艳）+ 高通透水晶内体 + 弧面镜面高光 + 菲涅尔描边与柔和阴影；
 * - [GlassRenderTier.Lightweight]（API 24–32 或无可用 Backdrop）：跳过离屏录制，直接绘制高通透清澈渐变 + 焦散与菲涅尔反光边；
 * - [GlassRenderTier.Off]：退回高对比纯色表面与 1dp 细描边。
 */
fun Modifier.clashLiquidGlass(
    shape: Shape = ContinuousRoundedCornerShape(22.dp),
    backdrop: Backdrop? = null,
    tier: GlassRenderTier? = null,
    palette: LiquidGlassPalette? = null,
    spec: LiquidGlassSpec = LiquidGlassSpecs.Card,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerBackdrop? = null,
): Modifier = composed {
    val contentBackdrop = LocalContentBackdrop.current
    val wallBackdrop = LocalWallBackdrop.current
    val resolvedBackdrop = backdrop
        ?: if (contentBackdrop !== emptyBackdrop()) contentBackdrop else wallBackdrop
    val resolvedTier = (tier ?: LocalGlassRenderTier.current).resolve()
    val resolvedPalette = palette ?: LocalLiquidPalette.current
    val isNight = LocalIsNight.current
    val extendedColors = LocalClashColors.current
    val isAmoledPureBlack = extendedColors.isAmoledPureBlack

    when {
        resolvedTier == GlassRenderTier.Off -> {
            val solidColor = if (spec.tintOverlay != Color.Unspecified) {
                spec.tintOverlay
            } else {
                extendedColors.surface
            }
            val borderColor = extendedColors.cardBorder
            this
                .clip(shape)
                .drawWithContent {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(outline = outline, color = solidColor)
                    drawContent()
                    drawOutline(
                        outline = outline,
                        color = borderColor,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
        }

        resolvedTier.usesRealtimeBackdrop && resolvedBackdrop !== emptyBackdrop() -> {
            val useLens = resolvedTier.usesLensRefraction &&
                shape is CornerBasedShape &&
                spec.refractionHeight > 0.dp &&
                spec.refractionAmount > 0.dp

            val shadowProvider: (() -> Shadow?)? = if (spec.shadowRadius > 0.dp && spec.shadowAlpha > 0f) {
                {
                    Shadow(
                        radius = spec.shadowRadius,
                        color = Color.Black.copy(
                            alpha = if (isNight) {
                                (spec.shadowAlpha * 1.45f).coerceAtMost(0.45f)
                            } else {
                                spec.shadowAlpha
                            }
                        ),
                    )
                }
            } else {
                null
            }

            this.drawBackdrop(
                backdrop = resolvedBackdrop,
                shape = { shape },
                effects = {
                    // 全应用彻底移除 blur 与 vibrancy，只保留纯净的 AGSL 光学边缘透镜折射
                    if (useLens) {
                        lens(
                            refractionHeight = spec.refractionHeight.toPx(),
                            refractionAmount = spec.refractionAmount.toPx(),
                            depthEffect = spec.depthEffect,
                            chromaticAberration = spec.chromaticAberration,
                        )
                    }
                },
                // 关闭 backdrop 自带的 BlendMode.Plus + BlurMaskFilter 高光节点，避免产生粗厚发白光圈
                highlight = null,
                shadow = shadowProvider,
                layerBlock = layerBlock,
                exportedBackdrop = exportedBackdrop,
                onDrawSurface = {
                    drawCrystalSurfaceOverlay(
                        palette = resolvedPalette,
                        spec = spec,
                        isNight = isNight,
                        isAmoledPureBlack = isAmoledPureBlack,
                        alphaMultiplier = spec.surfaceAlphaScale,
                    )
                },
                onDrawFront = {
                    // 仅绘制一层 0.65dp 细锐菲涅尔玻璃细边，通透自然不发白
                    if (spec.drawFresnelRim) {
                        drawCrystalEdgeAccents(
                            shape = shape,
                            palette = resolvedPalette,
                            drawInnerCaustic = false,
                            drawOuterFresnel = true,
                        )
                    }
                },
            )
        }

        else -> {
            // Lightweight（API 24–32 或无 Backdrop 采样源）：零离屏录制开销，纯绘制高通透液态玻璃 + 双面菲涅尔边
            val fallbackAlphaMultiplier = if (isAmoledPureBlack) {
                0.96f
            } else {
                spec.surfaceAlphaScale.coerceIn(0.30f, 0.85f)
            }
            this
                .clip(shape)
                .drawWithContent {
                    drawCrystalSurfaceOverlay(
                        palette = resolvedPalette,
                        spec = spec,
                        isNight = isNight,
                        isAmoledPureBlack = isAmoledPureBlack,
                        alphaMultiplier = fallbackAlphaMultiplier,
                    )
                    drawContent()
                    drawCrystalEdgeAccents(
                        shape = shape,
                        palette = resolvedPalette,
                        drawInnerCaustic = false,
                        drawOuterFresnel = spec.drawFresnelRim,
                    )
                }
        }
    }
}

/**
 * 绘制高通透液态玻璃内部清澈三段纵渐变内体、柔和折射光斑与顶部弧面镜面高光。
 */
internal fun DrawScope.drawCrystalSurfaceOverlay(
    palette: LiquidGlassPalette,
    spec: LiquidGlassSpec,
    isNight: Boolean,
    isAmoledPureBlack: Boolean,
    alphaMultiplier: Float,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val fillScale = if (isAmoledPureBlack) {
        max(alphaMultiplier, 0.88f)
    } else {
        alphaMultiplier.coerceIn(0f, 1f)
    }

    drawRect(
        brush = Brush.verticalGradient(
            0f to palette.fillTop.scaleAlpha(fillScale),
            0.52f to palette.fillMid.scaleAlpha(fillScale * 0.90f),
            1f to palette.fillBottom.scaleAlpha(fillScale),
        )
    )

    if (spec.tintOverlay != Color.Unspecified) {
        drawRect(color = spec.tintOverlay)
    }

    // 左上角极轻盈液态折射微光（保持玻璃中心清澈如水）
    val spotRadius = max(w * 0.48f, h * 0.45f).coerceAtLeast(1f)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(palette.ambientSpot.scaleAlpha(0.24f), Color.Transparent),
            center = Offset(w * 0.16f, min(h * 0.18f, 20.dp.toPx())),
            radius = spotRadius,
        )
    )

    // 顶部极细微镜面反光带（高度上限 12dp，避免顶部出现显眼白边）
    if (spec.drawDomeGloss) {
        val domeHeight = min(h * 0.20f, 12.dp.toPx())
        val domeInsetX = min(6.dp.toPx(), w * 0.08f)
        val domeTop = 1.dp.toPx()
        val domeBottom = (domeTop + domeHeight).coerceAtMost(h)
        if (domeBottom > domeTop && w > domeInsetX * 2f) {
            val domeCorner = min(domeHeight * 0.5f, 8.dp.toPx())
            val domeAlphaScale = if (isNight) 0.48f else 0.34f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.domeGlossTop.scaleAlpha(domeAlphaScale),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeBottom,
                ),
                topLeft = Offset(domeInsetX, domeTop),
                size = Size(w - domeInsetX * 2f, domeBottom - domeTop),
                cornerRadius = CornerRadius(domeCorner, domeCorner),
            )
        }
    }
}

/**
 * 绘制液态玻璃内部焦散微光带与外圈对角双面菲涅尔反光描边。
 */
internal fun DrawScope.drawCrystalEdgeAccents(
    shape: Shape,
    palette: LiquidGlassPalette,
    drawInnerCaustic: Boolean,
    drawOuterFresnel: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f) return

    val outline = shape.createOutline(size, layoutDirection, this)
    val clipBoundaryPath = outlineToPath(outline)

    if (drawInnerCaustic) {
        clipPath(clipBoundaryPath) {
            drawOutline(
                outline = outline,
                brush = Brush.linearGradient(
                    0f to Color.Transparent,
                    0.62f to palette.causticMid,
                    1f to palette.causticBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }
    }

    if (drawOuterFresnel) {
        // clipPath 裁掉描边外半边，1.2dp 描边实际内侧视觉厚度恰好为 0.6dp 发丝细边
        clipPath(clipBoundaryPath) {
            drawOutline(
                outline = outline,
                brush = Brush.linearGradient(
                    0f to palette.rimTop,
                    0.5f to palette.rimMid,
                    1f to palette.rimBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }
    }
}

private fun outlineToPath(outline: Outline): Path {
    return Path().apply {
        when (outline) {
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
}

internal fun Color.scaleAlpha(factor: Float): Color {
    return copy(alpha = (alpha * factor).coerceIn(0f, 1f))
}
