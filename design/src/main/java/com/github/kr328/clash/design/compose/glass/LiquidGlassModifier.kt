package com.github.kr328.clash.design.compose.glass

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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
    /** 零模糊可读性底衬透明度（0f..1f）：用于 Modal/Toast 等浮层压低底层文字干扰，保留边缘光学折射 */
    val backingAlpha: Float = 0f,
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

    /** 液态玻璃悬浮 Toast 胶囊（零模糊高可读底衬 + 边缘光学折射，避免与底层列表文字撞字） */
    val Toast = LiquidGlassSpec(
        refractionHeight = 12.dp,
        refractionAmount = 28.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.56f,
        highlightWidth = 0.75.dp,
        highlightAlpha = 0.62f,
        shadowRadius = 18.dp,
        shadowAlpha = 0.14f,
        backingAlpha = 0.74f,
    )

    /** 模态对话框 / BottomSheet / 悬浮菜单（适度提高零模糊底衬覆盖度，确保正文清晰且边缘折射通透） */
    val Modal = LiquidGlassSpec(
        refractionHeight = 18.dp,
        refractionAmount = 36.dp,
        depthEffect = true,
        chromaticAberration = true,
        surfaceAlphaScale = 0.78f,
        highlightWidth = 0.85.dp,
        highlightAlpha = 0.66f,
        shadowRadius = 24.dp,
        shadowAlpha = 0.18f,
        backingAlpha = 0.76f,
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
 *   （零模糊、零发雾增艳）+ 缓存的高通透水晶内体 + 弧面镜面高光 + 菲涅尔描边与柔和阴影；
 * - [GlassRenderTier.Lightweight]（API 24–32、省电/低内存降级或无可用 Backdrop）：
 *   跳过离屏录制，使用 `drawWithCache` 缓存轮廓与渐变，并保留外侧柔和浮空阴影；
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
    val context = LocalContext.current
    val contentBackdrop = LocalContentBackdrop.current
    val wallBackdrop = LocalWallBackdrop.current
    val resolvedBackdrop = backdrop
        ?: if (contentBackdrop !== emptyBackdrop()) contentBackdrop else wallBackdrop
    val resolvedTier = (tier ?: LocalGlassRenderTier.current).resolve(context)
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
                .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
                .clip(shape)
                .drawWithCache {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val borderStroke = Stroke(width = 1.dp.toPx())
                    onDrawWithContent {
                        drawOutline(outline = outline, color = solidColor)
                        drawContent()
                        drawOutline(
                            outline = outline,
                            color = borderColor,
                            style = borderStroke,
                        )
                    }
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

            // 缓存每帧复用所需的表面渐变与轮廓描边对象，避免 drawBackdrop 回调在滚动或动画帧中反复分配
            val surfaceCache = remember { CrystalSurfaceCache() }
            val edgeCache = remember { CrystalEdgeCache() }
            val backingAlpha = resolveBackingAlpha(
                baseAlpha = spec.backingAlpha,
                isNight = isNight,
                isLightweight = false,
            )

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
                    surfaceCache.draw(
                        drawScope = this,
                        palette = resolvedPalette,
                        spec = spec,
                        isNight = isNight,
                        isAmoledPureBlack = isAmoledPureBlack,
                        surfaceBaseColor = extendedColors.surface,
                        backingAlpha = backingAlpha,
                        alphaMultiplier = spec.surfaceAlphaScale,
                    )
                },
                onDrawFront = {
                    if (spec.drawInnerCaustic || spec.drawFresnelRim) {
                        edgeCache.draw(
                            drawScope = this,
                            shape = shape,
                            palette = resolvedPalette,
                            highlightWidth = spec.highlightWidth,
                            highlightAlpha = spec.highlightAlpha,
                            drawInnerCaustic = spec.drawInnerCaustic,
                            drawOuterFresnel = spec.drawFresnelRim,
                        )
                    }
                },
            )
        }

        else -> {
            // Lightweight（API 24–32、省电/低内存降级或无 Backdrop 采样源）：
            // 零离屏录制开销，通过 drawWithCache 缓存全部轮廓与渐变，并保留柔和外阴影以维持悬浮层次感
            val fallbackAlphaMultiplier = if (isAmoledPureBlack) {
                0.96f
            } else {
                spec.surfaceAlphaScale.coerceIn(0.32f, 0.88f)
            }
            val fallbackBackingAlpha = resolveBackingAlpha(
                baseAlpha = spec.backingAlpha,
                isNight = isNight,
                isLightweight = true,
            )

            val shadowModifier = if (spec.shadowRadius > 0.dp && spec.shadowAlpha > 0f) {
                Modifier.drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 2f || h <= 2f) {
                        return@drawWithCache onDrawBehind {}
                    }
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val interiorPath = outline.toClipPath()
                    val effectiveAlpha = if (isNight) {
                        (spec.shadowAlpha * 1.45f).coerceAtMost(0.38f)
                    } else {
                        (spec.shadowAlpha * 0.95f).coerceAtMost(0.24f)
                    }
                    val blurRadiusPx = (spec.shadowRadius.toPx() * 0.65f).coerceIn(2f, 18.dp.toPx())
                    val offsetYPx = (spec.shadowRadius.toPx() * 0.16f).coerceIn(1.dp.toPx(), 4.dp.toPx())

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val androidPath = interiorPath.asAndroidPath()
                        val shadowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                            style = AndroidPaint.Style.FILL
                            color = Color.Black.copy(alpha = effectiveAlpha).toArgb()
                            maskFilter = BlurMaskFilter(blurRadiusPx, BlurMaskFilter.Blur.NORMAL)
                        }
                        onDrawBehind {
                            // 使用 ClipOp.Difference 裁掉玻璃内部，仅在轮廓外侧投射柔和阴影，不使半透明玻璃发灰
                            clipPath(interiorPath, clipOp = ClipOp.Difference) {
                                translate(top = offsetYPx) {
                                    drawIntoCanvas { canvas ->
                                        canvas.nativeCanvas.drawPath(androidPath, shadowPaint)
                                    }
                                }
                            }
                        }
                    } else {
                        // API 24–27 硬件画布不支持 BlurMaskFilter，使用双层柔和外扩轮廓提供浮空层次
                        val outerColor = Color.Black.copy(alpha = effectiveAlpha * 0.42f)
                        val innerColor = Color.Black.copy(alpha = effectiveAlpha * 0.58f)
                        val outerStroke = Stroke(width = (blurRadiusPx * 0.55f).coerceAtLeast(2f))
                        val innerStroke = Stroke(width = (blurRadiusPx * 0.25f).coerceAtLeast(1f))
                        onDrawBehind {
                            clipPath(interiorPath, clipOp = ClipOp.Difference) {
                                translate(top = offsetYPx) {
                                    drawOutline(outline = outline, color = outerColor, style = outerStroke)
                                    drawOutline(outline = outline, color = innerColor, style = innerStroke)
                                }
                            }
                        }
                    }
                }
            } else {
                Modifier
            }

            this
                .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
                .then(shadowModifier)
                .clip(shape)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) {
                        return@drawWithCache onDrawWithContent { drawContent() }
                    }

                    val surfaceParams = buildCrystalSurfaceDrawData(
                        width = w,
                        height = h,
                        density = density,
                        palette = resolvedPalette,
                        spec = spec,
                        isNight = isNight,
                        isAmoledPureBlack = isAmoledPureBlack,
                        surfaceBaseColor = extendedColors.surface,
                        backingAlpha = fallbackBackingAlpha,
                        alphaMultiplier = fallbackAlphaMultiplier,
                    )

                    val edgeParams = if (spec.drawInnerCaustic || spec.drawFresnelRim) {
                        buildCrystalEdgeDrawData(
                            size = size,
                            layoutDirection = layoutDirection,
                            density = density,
                            shape = shape,
                            palette = resolvedPalette,
                            highlightWidth = spec.highlightWidth,
                            highlightAlpha = spec.highlightAlpha,
                            drawInnerCaustic = spec.drawInnerCaustic,
                            drawOuterFresnel = spec.drawFresnelRim,
                            densityScope = this,
                        )
                    } else {
                        null
                    }

                    onDrawWithContent {
                        drawCrystalSurface(surfaceParams)
                        drawContent()
                        if (edgeParams != null) {
                            drawCrystalEdge(edgeParams)
                        }
                    }
                }
        }
    }
}

private fun resolveBackingAlpha(
    baseAlpha: Float,
    isNight: Boolean,
    isLightweight: Boolean,
): Float {
    if (baseAlpha <= 0f) return 0f
    val nightAdjust = if (isNight) 1.04f else 1f
    val lightweightAdjust = if (isLightweight) 1.08f else 1f
    return (baseAlpha * nightAdjust * lightweightAdjust).coerceIn(0f, 0.90f)
}

private class CrystalSurfaceDrawData(
    val backingColor: Color,
    val fillBrush: Brush,
    val tintOverlay: Color,
    val spotBrush: Brush,
    val domeBrush: Brush?,
    val domeTopLeft: Offset,
    val domeSize: Size,
    val domeCorner: CornerRadius,
)

private fun buildCrystalSurfaceDrawData(
    width: Float,
    height: Float,
    density: Float,
    palette: LiquidGlassPalette,
    spec: LiquidGlassSpec,
    isNight: Boolean,
    isAmoledPureBlack: Boolean,
    surfaceBaseColor: Color,
    backingAlpha: Float,
    alphaMultiplier: Float,
): CrystalSurfaceDrawData {
    val fillScale = if (isAmoledPureBlack) {
        max(alphaMultiplier, 0.88f)
    } else {
        alphaMultiplier.coerceIn(0f, 1f)
    }

    val backingColor = if (backingAlpha > 0.001f) {
        surfaceBaseColor.copy(alpha = backingAlpha)
    } else {
        Color.Unspecified
    }

    val fillBrush = Brush.verticalGradient(
        0f to palette.fillTop.scaleAlpha(fillScale),
        0.52f to palette.fillMid.scaleAlpha(fillScale * 0.90f),
        1f to palette.fillBottom.scaleAlpha(fillScale),
    )

    val spotRadius = max(width * 0.48f, height * 0.45f).coerceAtLeast(1f)
    val spotBrush = Brush.radialGradient(
        colors = listOf(palette.ambientSpot.scaleAlpha(0.24f), Color.Transparent),
        center = Offset(width * 0.16f, min(height * 0.18f, 20f * density)),
        radius = spotRadius,
    )

    var domeBrush: Brush? = null
    var domeTopLeft = Offset.Zero
    var domeSize = Size.Zero
    var domeCorner = CornerRadius.Zero

    if (spec.drawDomeGloss) {
        val domeHeight = min(height * 0.20f, 12f * density)
        val domeInsetX = min(6f * density, width * 0.08f)
        val domeTop = 1f * density
        val domeBottom = (domeTop + domeHeight).coerceAtMost(height)
        if (domeBottom > domeTop && width > domeInsetX * 2f) {
            val radius = min(domeHeight * 0.5f, 8f * density)
            val domeAlphaScale = if (isNight) 0.48f else 0.34f
            domeBrush = Brush.verticalGradient(
                colors = listOf(
                    palette.domeGlossTop.scaleAlpha(domeAlphaScale),
                    Color.Transparent,
                ),
                startY = domeTop,
                endY = domeBottom,
            )
            domeTopLeft = Offset(domeInsetX, domeTop)
            domeSize = Size(width - domeInsetX * 2f, domeBottom - domeTop)
            domeCorner = CornerRadius(radius, radius)
        }
    }

    return CrystalSurfaceDrawData(
        backingColor = backingColor,
        fillBrush = fillBrush,
        tintOverlay = spec.tintOverlay,
        spotBrush = spotBrush,
        domeBrush = domeBrush,
        domeTopLeft = domeTopLeft,
        domeSize = domeSize,
        domeCorner = domeCorner,
    )
}

private fun DrawScope.drawCrystalSurface(data: CrystalSurfaceDrawData) {
    if (data.backingColor != Color.Unspecified) {
        drawRect(color = data.backingColor)
    }
    drawRect(brush = data.fillBrush)
    if (data.tintOverlay != Color.Unspecified) {
        drawRect(color = data.tintOverlay)
    }
    drawRect(brush = data.spotBrush)
    val domeBrush = data.domeBrush
    if (domeBrush != null) {
        drawRoundRect(
            brush = domeBrush,
            topLeft = data.domeTopLeft,
            size = data.domeSize,
            cornerRadius = data.domeCorner,
        )
    }
}

private class CrystalEdgeDrawData(
    val outline: Outline,
    val clipBoundaryPath: Path,
    val causticBrush: Brush?,
    val causticStroke: Stroke?,
    val rimBrush: Brush?,
    val rimStroke: Stroke?,
)

private fun buildCrystalEdgeDrawData(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Float,
    shape: Shape,
    palette: LiquidGlassPalette,
    highlightWidth: Dp,
    highlightAlpha: Float,
    drawInnerCaustic: Boolean,
    drawOuterFresnel: Boolean,
    densityScope: androidx.compose.ui.unit.Density,
    reusableClipPath: Path = Path(),
): CrystalEdgeDrawData? {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f) return null

    val clampedWidth = highlightWidth.coerceIn(0.dp, 2.dp)
    if (clampedWidth <= 0.dp || highlightAlpha <= 0f) return null

    // 以默认 spec.highlightAlpha (0.62f) 为基准换算缩放系数，确保默认态保持细腻发丝质感
    val rimAlphaScale = (highlightAlpha / 0.62f).coerceIn(0f, 1.45f)
    val outline = shape.createOutline(size, layoutDirection, densityScope)
    val clipPath = outline.toClipPath(reusableClipPath)

    val causticBrush: Brush?
    val causticStroke: Stroke?
    if (drawInnerCaustic) {
        val causticAlphaScale = rimAlphaScale * 0.58f
        causticBrush = Brush.linearGradient(
            0f to Color.Transparent,
            0.62f to palette.causticMid.scaleAlpha(causticAlphaScale),
            1f to palette.causticBottom.scaleAlpha(causticAlphaScale),
            start = Offset.Zero,
            end = Offset(w, h),
        )
        causticStroke = Stroke(width = clampedWidth.value * 3.0f * density)
    } else {
        causticBrush = null
        causticStroke = null
    }

    val rimBrush: Brush?
    val rimStroke: Stroke?
    if (drawOuterFresnel) {
        rimBrush = Brush.linearGradient(
            0f to palette.rimTop.scaleAlpha(rimAlphaScale),
            0.5f to palette.rimMid.scaleAlpha(rimAlphaScale),
            1f to palette.rimBottom.scaleAlpha(rimAlphaScale),
            start = Offset.Zero,
            end = Offset(w, h),
        )
        // clipPath 裁掉描边外半边，使内侧视觉厚度严格等于 highlightWidth 的发丝细边
        rimStroke = Stroke(width = clampedWidth.value * 2f * density)
    } else {
        rimBrush = null
        rimStroke = null
    }

    return CrystalEdgeDrawData(
        outline = outline,
        clipBoundaryPath = clipPath,
        causticBrush = causticBrush,
        causticStroke = causticStroke,
        rimBrush = rimBrush,
        rimStroke = rimStroke,
    )
}

private fun DrawScope.drawCrystalEdge(data: CrystalEdgeDrawData) {
    if (data.causticBrush == null && data.rimBrush == null) return
    clipPath(data.clipBoundaryPath) {
        if (data.causticBrush != null && data.causticStroke != null) {
            drawOutline(
                outline = data.outline,
                brush = data.causticBrush,
                style = data.causticStroke,
            )
        }
        if (data.rimBrush != null && data.rimStroke != null) {
            drawOutline(
                outline = data.outline,
                brush = data.rimBrush,
                style = data.rimStroke,
            )
        }
    }
}

/**
 * 为 `drawBackdrop` 的 `onDrawSurface` 回调缓存表面渐变对象，仅在尺寸或材质参数变化时重建。
 */
private class CrystalSurfaceCache {
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedDensity = -1f
    private var cachedPalette: LiquidGlassPalette? = null
    private var cachedSpec: LiquidGlassSpec? = null
    private var cachedIsNight = false
    private var cachedAmoled = false
    private var cachedSurfaceBase = Color.Unspecified
    private var cachedBackingAlpha = -1f
    private var cachedAlphaScale = -1f
    private var data: CrystalSurfaceDrawData? = null

    fun draw(
        drawScope: DrawScope,
        palette: LiquidGlassPalette,
        spec: LiquidGlassSpec,
        isNight: Boolean,
        isAmoledPureBlack: Boolean,
        surfaceBaseColor: Color,
        backingAlpha: Float,
        alphaMultiplier: Float,
    ) {
        val w = drawScope.size.width
        val h = drawScope.size.height
        if (w <= 0f || h <= 0f) return

        val density = drawScope.density
        val current = data
        if (current == null ||
            cachedWidth != w ||
            cachedHeight != h ||
            cachedDensity != density ||
            cachedPalette != palette ||
            cachedSpec != spec ||
            cachedIsNight != isNight ||
            cachedAmoled != isAmoledPureBlack ||
            cachedSurfaceBase != surfaceBaseColor ||
            cachedBackingAlpha != backingAlpha ||
            cachedAlphaScale != alphaMultiplier
        ) {
            cachedWidth = w
            cachedHeight = h
            cachedDensity = density
            cachedPalette = palette
            cachedSpec = spec
            cachedIsNight = isNight
            cachedAmoled = isAmoledPureBlack
            cachedSurfaceBase = surfaceBaseColor
            cachedBackingAlpha = backingAlpha
            cachedAlphaScale = alphaMultiplier
            data = buildCrystalSurfaceDrawData(
                width = w,
                height = h,
                density = density,
                palette = palette,
                spec = spec,
                isNight = isNight,
                isAmoledPureBlack = isAmoledPureBlack,
                surfaceBaseColor = surfaceBaseColor,
                backingAlpha = backingAlpha,
                alphaMultiplier = alphaMultiplier,
            )
        }

        data?.let { drawScope.drawCrystalSurface(it) }
    }
}

/**
 * 为 `drawBackdrop` 的 `onDrawFront` 回调缓存 `Outline`/`Path` 与边缘渐变，仅在几何或材质参数变化时重建。
 */
private class CrystalEdgeCache {
    private val reusablePath = Path()
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedLayoutDir: LayoutDirection? = null
    private var cachedDensity = -1f
    private var cachedShape: Shape? = null
    private var cachedPalette: LiquidGlassPalette? = null
    private var cachedHighlightWidth = Dp.Unspecified
    private var cachedHighlightAlpha = -1f
    private var cachedCaustic = false
    private var cachedFresnel = false
    private var data: CrystalEdgeDrawData? = null

    fun draw(
        drawScope: DrawScope,
        shape: Shape,
        palette: LiquidGlassPalette,
        highlightWidth: Dp,
        highlightAlpha: Float,
        drawInnerCaustic: Boolean,
        drawOuterFresnel: Boolean,
    ) {
        val w = drawScope.size.width
        val h = drawScope.size.height
        if (w <= 2f || h <= 2f) return

        val layoutDir = drawScope.layoutDirection
        val density = drawScope.density
        if (cachedWidth != w ||
            cachedHeight != h ||
            cachedLayoutDir != layoutDir ||
            cachedDensity != density ||
            cachedShape != shape ||
            cachedPalette != palette ||
            cachedHighlightWidth != highlightWidth ||
            cachedHighlightAlpha != highlightAlpha ||
            cachedCaustic != drawInnerCaustic ||
            cachedFresnel != drawOuterFresnel
        ) {
            cachedWidth = w
            cachedHeight = h
            cachedLayoutDir = layoutDir
            cachedDensity = density
            cachedShape = shape
            cachedPalette = palette
            cachedHighlightWidth = highlightWidth
            cachedHighlightAlpha = highlightAlpha
            cachedCaustic = drawInnerCaustic
            cachedFresnel = drawOuterFresnel
            data = buildCrystalEdgeDrawData(
                size = drawScope.size,
                layoutDirection = layoutDir,
                density = density,
                shape = shape,
                palette = palette,
                highlightWidth = highlightWidth,
                highlightAlpha = highlightAlpha,
                drawInnerCaustic = drawInnerCaustic,
                drawOuterFresnel = drawOuterFresnel,
                densityScope = drawScope,
                reusableClipPath = reusablePath,
            )
        }

        data?.let { drawScope.drawCrystalEdge(it) }
    }
}

internal fun Color.scaleAlpha(factor: Float): Color {
    return copy(alpha = (alpha * factor).coerceIn(0f, 1f))
}
