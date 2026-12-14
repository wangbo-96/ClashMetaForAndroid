package com.github.kr328.clash.design.compose.screen.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.util.AppBackgroundManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * 轻量缩略图缓存（最多保留 2 组 `(version, isNight)` 条目），避免进入设置页或重组时重复解码相册缩略图。
 */
private object AppearanceSwatchCache {
    private data class Key(val version: Long, val isNight: Boolean)

    private val lock = Any()
    private val cache = object : LinkedHashMap<Key, ImageBitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, ImageBitmap>?): Boolean {
            return size > 2
        }
    }

    fun peek(version: Long, isNight: Boolean): ImageBitmap? {
        synchronized(lock) {
            return cache[Key(version, isNight)]
        }
    }

    fun load(context: Context, version: Long, isNight: Boolean): ImageBitmap? {
        val key = Key(version, isNight)
        synchronized(lock) {
            cache[key]?.let { return it }
        }

        val bitmap: Bitmap? = decodeDownsampledSwatch(context)
            ?: AppBackgroundManager.getRawCustomBitmap(context, version)
            ?: AppBackgroundManager.getSoftGlassBitmap(context, isNight, version)

        val imageBitmap = bitmap?.asImageBitmap()
        synchronized(lock) {
            val iterator = cache.entries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().key.version != version) {
                    iterator.remove()
                }
            }
            if (imageBitmap != null) {
                cache[key] = imageBitmap
            }
        }
        return imageBitmap
    }

    private fun decodeDownsampledSwatch(context: Context): Bitmap? {
        val file = AppBackgroundManager.getCustomImageFile(context)
        if (!file.isFile || file.length() <= 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val srcMax = max(bounds.outWidth, bounds.outHeight)
            if (srcMax <= 0) return null

            var sampleSize = 1
            while (srcMax / (sampleSize * 2) >= 160) {
                sampleSize *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
        } catch (_: Throwable) {
            null
        }
    }
}

/**
 * 设置页顶部“外观与背景”快捷卡左侧 40dp 实时预览缩略色块（忠实移植自 `SettingsDesign.AppearanceSwatchDrawable`）：
 * - 预设背景渲染真实对角渐变与日夜自适应柔和光晕；
 * - 相册自定义图片异步解码等比裁剪缩略图（加载中或缺失时平滑回退为主题渐变光球）；
 * - 默认主题渲染主题色柔和光球；
 * - 统一叠合液态玻璃顶部镜面弧光、外圈轮廓界定线与对角菲涅尔高光细边。
 */
@Composable
fun AppearanceSwatch(
    background: AppBackground,
    isNight: Boolean,
    backgroundVersion: Long,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val shape = RoundedCornerShape(cornerRadius)

    val initialPhoto = remember(background, backgroundVersion, isNight) {
        if (background == AppBackground.CustomImage) {
            AppearanceSwatchCache.peek(backgroundVersion, isNight)
        } else {
            null
        }
    }
    val customPhoto by produceState(
        initialValue = initialPhoto,
        keys = arrayOf<Any>(background, backgroundVersion, isNight),
    ) {
        if (background != AppBackground.CustomImage) {
            value = null
            return@produceState
        }
        val cached = AppearanceSwatchCache.peek(backgroundVersion, isNight)
        if (cached != null) {
            value = cached
        } else {
            value = withContext(Dispatchers.IO) {
                AppearanceSwatchCache.load(context.applicationContext, backgroundVersion, isNight)
            }
        }
    }

    val paletteColors = remember(background, isNight) {
        background.paletteColors(isNight).map { Color(it) }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val minSide = min(w, h)
                val cornerPx = cornerRadius.toPx()
                val rimWidthPx = 1.15.dp.toPx()
                val halfRim = rimWidthPx * 0.5f
                val outerDefWidthPx = 0.7.dp.toPx()

                val domeInsetX = minSide * 0.10f
                val domeTop = 0.9.dp.toPx()
                val domeBottom = h * 0.46f
                val domeHeight = (domeBottom - domeTop).coerceAtLeast(1f)
                val domeBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 54f else 118f) / 255f),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeBottom,
                )

                val outerDefColor = if (isNight) {
                    Color.White.copy(alpha = 42f / 255f)
                } else {
                    colors.cardBorder.copy(alpha = 175f / 255f)
                }

                val rimMidAlpha = when {
                    isNight -> 90f / 255f
                    background == AppBackground.PureMinimal -> 36f / 255f
                    else -> 64f / 255f
                }
                val rimBrush = if (isNight) {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 178f / 255f),
                        0.5f to colors.primary.copy(alpha = rimMidAlpha),
                        1f to Color.White.copy(alpha = 118f / 255f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                } else {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 245f / 255f),
                        0.5f to colors.primary.copy(alpha = rimMidAlpha),
                        1f to Color.White.copy(alpha = 215f / 255f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                }

                val rimRadius = (cornerPx - halfRim).coerceAtLeast(2f)

                onDrawWithContent {
                    drawContent()

                    if (w > domeInsetX * 2f) {
                        val domeCorner = domeHeight * 0.55f
                        drawRoundRect(
                            brush = domeBrush,
                            topLeft = Offset(domeInsetX, domeTop),
                            size = Size(w - domeInsetX * 2f, domeHeight),
                            cornerRadius = CornerRadius(domeCorner, domeCorner),
                        )
                    }

                    val rimTopLeft = Offset(halfRim, halfRim)
                    val rimSize = Size((w - rimWidthPx).coerceAtLeast(1f), (h - rimWidthPx).coerceAtLeast(1f))
                    val rimCorner = CornerRadius(rimRadius, rimRadius)
                    drawRoundRect(
                        color = outerDefColor,
                        topLeft = rimTopLeft,
                        size = rimSize,
                        cornerRadius = rimCorner,
                        style = Stroke(width = outerDefWidthPx),
                    )
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = rimTopLeft,
                        size = rimSize,
                        cornerRadius = rimCorner,
                        style = Stroke(width = rimWidthPx),
                    )
                }
            },
    ) {
        val photo = customPhoto
        if (background == AppBackground.CustomImage && photo != null) {
            Image(
                bitmap = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            SwatchGradientBody(
                background = background,
                isNight = isNight,
                paletteColors = paletteColors,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SwatchGradientBody(
    background: AppBackground,
    isNight: Boolean,
    paletteColors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors

    Canvas(modifier = modifier) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val minSide = min(w, h)

        if (paletteColors.size >= 2) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = paletteColors,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
            )
            if (isNight) {
                val (coreColor, midColor) = when (background) {
                    AppBackground.MintMist ->
                        Color(0xB05EEAD4) to Color(0x5214B8A6)
                    AppBackground.OceanBreeze ->
                        Color(0xAC7DD3FC) to Color(0x520284C7)
                    AppBackground.TwilightLavender ->
                        Color(0xA8DDD6FE) to Color(0x547C3AED)
                    AppBackground.WarmPeach ->
                        Color(0xA8FDBFA3) to Color(0x52DF6232)
                    AppBackground.SoftPaper ->
                        Color(0x84E7D5BC) to Color(0x3A8E724D)
                    AppBackground.PureMinimal ->
                        Color(0x6ECBD5E1) to Color(0x2E475569)
                    else -> Color.Transparent to Color.Transparent
                }
                drawRect(
                    brush = Brush.radialGradient(
                        0f to coreColor,
                        0.52f to midColor,
                        1f to Color.Transparent,
                        center = Offset(w * 0.48f, h * 0.46f),
                        radius = (minSide * 0.62f).coerceAtLeast(1f),
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 68f / 255f), Color.Transparent),
                        center = Offset(w * 0.34f, h * 0.30f),
                        radius = (minSide * 0.36f).coerceAtLeast(1f),
                    )
                )
            } else {
                val (washCore, washMid) = when (background) {
                    AppBackground.MintMist ->
                        Color(0x7E2DD4BF) to Color(0x366EE7B7)
                    AppBackground.OceanBreeze ->
                        Color(0x7A38BDF8) to Color(0x347DD3FC)
                    AppBackground.TwilightLavender ->
                        Color(0x76A78BFA) to Color(0x34C4B5FD)
                    AppBackground.WarmPeach ->
                        Color(0x72FB923C) to Color(0x32FDBA74)
                    AppBackground.SoftPaper ->
                        Color(0x4EC8AC85) to Color(0x24D6C6AA)
                    AppBackground.PureMinimal ->
                        Color(0x48CBD5E1) to Color(0x1EE2E8F0)
                    else -> Color.Transparent to Color.Transparent
                }
                drawRect(
                    brush = Brush.radialGradient(
                        0f to washCore,
                        0.55f to washMid,
                        1f to Color.Transparent,
                        center = Offset(w * 0.68f, h * 0.72f),
                        radius = (minSide * 0.85f).coerceAtLeast(1f),
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 180f / 255f), Color.Transparent),
                        center = Offset(w * 0.28f, h * 0.26f),
                        radius = (minSide * 0.68f).coerceAtLeast(1f),
                    )
                )
            }
        } else {
            // Default 背景或自定义图缺失回退：渲染主题色柔和光球
            if (isNight) {
                val baseStart = lerp(Color(0xFF0C1A18), colors.primaryContainer, 0.50f)
                val baseEnd = Color(0xFF081211)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(baseStart, baseEnd),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        0f to colors.onPrimaryContainer.copy(alpha = 176f / 255f),
                        0.52f to colors.primary.copy(alpha = 84f / 255f),
                        1f to Color.Transparent,
                        center = Offset(w * 0.48f, h * 0.46f),
                        radius = (minSide * 0.64f).coerceAtLeast(1f),
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 70f / 255f), Color.Transparent),
                        center = Offset(w * 0.34f, h * 0.30f),
                        radius = (minSide * 0.36f).coerceAtLeast(1f),
                    )
                )
            } else {
                val baseStart = lerp(Color.White, colors.primaryContainer, 0.62f)
                val baseEnd = lerp(colors.primaryContainer, colors.heroStart, 0.24f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(baseStart, baseEnd),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        0f to colors.heroEnd.copy(alpha = 134f / 255f),
                        0.55f to colors.heroStart.copy(alpha = 58f / 255f),
                        1f to Color.Transparent,
                        center = Offset(w * 0.64f, h * 0.68f),
                        radius = (minSide * 0.80f).coerceAtLeast(1f),
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 185f / 255f), Color.Transparent),
                        center = Offset(w * 0.28f, h * 0.26f),
                        radius = (minSide * 0.66f).coerceAtLeast(1f),
                    )
                )
            }
        }
    }
}
