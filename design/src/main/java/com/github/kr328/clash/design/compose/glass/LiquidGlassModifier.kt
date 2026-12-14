package com.github.kr328.clash.design.compose.glass

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.max
import kotlin.math.min

/**
 * 单个液态玻璃表面的光学与材质参数配置。
 */
@Immutable
data class LiquidGlassSpec(
    val blurRadius: Dp = 20.dp,
    val refractionHeight: Dp = 14.dp,
    val refractionAmount: Dp = 26.dp,
    val depthEffect: Boolean = true,
    val chromaticAberration: Boolean = false,
    val enableVibrancy: Boolean = true,
    val surfaceAlphaScale: Float = 0.68f,
    val highlightWidth: Dp = 1.dp,
    val highlightAlpha: Float = 0.85f,
    val shadowRadius: Dp = 16.dp,
    val shadowAlpha: Float = 0.10f,
    val drawDomeGloss: Boolean = true,
    val drawInnerCaustic: Boolean = true,
    val drawFresnelRim: Boolean = true,
    val tintOverlay: Color = Color.Unspecified,
)

/**
 * 常用液态玻璃材质预设（严格遵循“Chrome 完整折射 vs. Content 轻量材质”分层预算）。
 */
object LiquidGlassSpecs {
    /** 首页少量固定大卡片（≤ 5 张） */
    val Card = LiquidGlassSpec(
        blurRadius = 20.dp,
        refractionHeight = 14.dp,
        refractionAmount = 26.dp,
        depthEffect = true,
        chromaticAberration = false,
        surfaceAlphaScale = 0.68f,
        shadowRadius = 14.dp,
        shadowAlpha = 0.08f,
    )

    /** 顶部悬浮胶囊栏与底部悬浮液态导航栏 */
    val ChromeBar = LiquidGlassSpec(
        blurRadius = 24.dp,
        refractionHeight = 16.dp,
        refractionAmount = 32.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.60f,
        shadowRadius = 20.dp,
        shadowAlpha = 0.12f,
    )

    /** 悬浮胶囊按钮 */
    val FloatingButton = LiquidGlassSpec(
        blurRadius = 18.dp,
        refractionHeight = 12.dp,
        refractionAmount = 24.dp,
        depthEffect = true,
        chromaticAberration = false,
        surfaceAlphaScale = 0.64f,
        shadowRadius = 12.dp,
        shadowAlpha = 0.09f,
    )

    /** 液态玻璃悬浮 Toast 胶囊 */
    val Toast = LiquidGlassSpec(
        blurRadius = 22.dp,
        refractionHeight = 12.dp,
        refractionAmount = 24.dp,
        depthEffect = true,
        chromaticAberration = false,
        surfaceAlphaScale = 0.70f,
        shadowRadius = 18.dp,
        shadowAlpha = 0.12f,
    )

    /** 模态对话框 / BottomSheet 浮层 */
    val Modal = LiquidGlassSpec(
        blurRadius = 28.dp,
        refractionHeight = 18.dp,
        refractionAmount = 34.dp,
        depthEffect = true,
        chromaticAberration = false,
        surfaceAlphaScale = 0.80f,
        shadowRadius = 24.dp,
        shadowAlpha = 0.16f,
    )

    /** 导航栏 / 模式条内层透镜液滴（近乎无模糊、突出边缘折射与色散） */
    val DropletLens = LiquidGlassSpec(
        blurRadius = 2.dp,
        refractionHeight = 11.dp,
        refractionAmount = 24.dp,
        depthEffect = true,
        chromaticAberration = true,
        enableVibrancy = false,
        surfaceAlphaScale = 0.36f,
        highlightWidth = 1.dp,
        highlightAlpha = 0.92f,
        shadowRadius = 8.dp,
        shadowAlpha = 0.08f,
    )
}

/**
 * 为任意可组合项应用 ClashMetaForAndroid iOS 26 液态玻璃材质：
 * - [GlassRenderTier.FullRefraction]（API 33+）：`drawBackdrop` 执行 `vibrancy`（AMOLED 纯黑夜间自动跳过防抬灰）
 *   → `blur` → AGSL `lens` 边缘折射（仅对 [CornerBasedShape] 启用）→ 水晶内体与弧面高光 → 菲涅尔描边与柔和阴影；
 * - [GlassRenderTier.LightBlur]（API 31–32）：`drawBackdrop` 执行硬件 `RenderEffect` 模糊 + 弧面高光与菲涅尔描边；
 * - [GlassRenderTier.FrostedFallback]（API 24–30 或无可用 Backdrop）：跳过离屏录制，直接绘制通透磨砂渐变 + 焦散与菲涅尔反光边；
 * - [GlassRenderTier.Off]：退回高对比纯色表面与 1dp 细描边。
 */
fun Modifier.clashLiquidGlass(
    shape: Shape = RoundedCornerShape(22.dp),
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

            val highlightProvider: (() -> Highlight?)? = if (spec.drawFresnelRim) {
                {
                    Highlight(
                        width = spec.highlightWidth,
                        alpha = spec.highlightAlpha,
                        style = if (resolvedTier.usesLensRefraction) {
                            HighlightStyle.Default(
                                intensity = if (isNight) 0.42f else 0.62f,
                                angle = 45f,
                                falloff = 1.0f,
                            )
                        } else {
                            HighlightStyle.Plain(
                                color = resolvedPalette.rimTop.copy(
                                    alpha = if (isNight) 0.44f else 0.72f
                                )
                            )
                        },
                    )
                }
            } else {
                null
            }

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
                    // AMOLED 纯黑暗夜模式下严格跳过 vibrancy，防止黑色像素被提亮抬灰
                    if (spec.enableVibrancy && !isAmoledPureBlack) {
                        vibrancy()
                    }
                    if (spec.blurRadius > 0.dp) {
                        blur(radius = spec.blurRadius.toPx())
                    }
                    if (useLens) {
                        lens(
                            refractionHeight = spec.refractionHeight.toPx(),
                            refractionAmount = spec.refractionAmount.toPx(),
                            depthEffect = spec.depthEffect,
                            chromaticAberration = spec.chromaticAberration,
                        )
                    }
                },
                highlight = highlightProvider,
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
                    if (spec.drawInnerCaustic || (!resolvedTier.usesLensRefraction && spec.drawFresnelRim)) {
                        drawCrystalEdgeAccents(
                            shape = shape,
                            palette = resolvedPalette,
                            drawInnerCaustic = spec.drawInnerCaustic,
                            drawOuterFresnel = !resolvedTier.usesLensRefraction && spec.drawFresnelRim,
                        )
                    }
                },
            )
        }

        else -> {
            // FrostedFallback（API 24–30 或无 Backdrop 采样源）：零离屏录制开销，纯绘制磨砂玻璃 + 弧面高光 + 双面菲涅尔边
            val fallbackAlphaMultiplier = if (isAmoledPureBlack) 0.98f else 1.0f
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
                        drawInnerCaustic = spec.drawInnerCaustic,
                        drawOuterFresnel = spec.drawFresnelRim,
                    )
                }
        }
    }
}

/**
 * 绘制液态玻璃内部清透三段纵渐变内体、左上折射光斑与顶部弧面镜面高光。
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
            0.52f to palette.fillMid.scaleAlpha(fillScale * 0.92f),
            1f to palette.fillBottom.scaleAlpha(fillScale),
        )
    )

    if (spec.tintOverlay != Color.Unspecified) {
        drawRect(color = spec.tintOverlay)
    }

    // 左上角柔和液态折射辉光
    val spotRadius = max(w * 0.58f, h * 0.55f).coerceAtLeast(1f)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(palette.ambientSpot, Color.Transparent),
            center = Offset(w * 0.18f, min(h * 0.22f, 28.dp.toPx())),
            radius = spotRadius,
        )
    )

    // 顶部弧面镜面高光（高度上限 40dp，避免大型多行容器发白）
    if (spec.drawDomeGloss) {
        val domeHeight = min(h * 0.42f, 40.dp.toPx())
        val domeInsetX = min(6.dp.toPx(), w * 0.08f)
        val domeTop = 1.2.dp.toPx()
        val domeBottom = (domeTop + domeHeight).coerceAtMost(h)
        if (domeBottom > domeTop && w > domeInsetX * 2f) {
            val domeCorner = min(domeHeight * 0.5f, 16.dp.toPx())
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.domeGlossTop.scaleAlpha(if (isNight) 0.85f else 0.92f),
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
                style = Stroke(width = 2.4.dp.toPx()),
            )
        }
    }

    if (drawOuterFresnel) {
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
                style = Stroke(width = 2.2.dp.toPx()),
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
