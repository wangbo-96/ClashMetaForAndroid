package com.github.kr328.clash.design.compose.glass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalBackgroundVersion
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * 内存级相册壁纸 `ImageBitmap` LRU 缓存（最多保留 2 组 `(version, maxEdgePx)` 清晰原图条目），
 * 全应用零模糊，直接使用清晰原图并在版本升级后自动清理旧图。
 */
private object WallpaperBitmapCache {
    private const val MAX_ENTRIES = 2

    private data class CacheKey(
        val version: Long,
        val maxEdgePx: Int,
    )

    private val lock = Any()
    private val cache = object : LinkedHashMap<CacheKey, ImageBitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, ImageBitmap>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    fun peek(version: Long, maxEdgePx: Int): ImageBitmap? {
        synchronized(lock) {
            return cache[CacheKey(version, maxEdgePx)]
        }
    }

    fun load(
        context: Context,
        version: Long,
        maxEdgePx: Int,
    ): ImageBitmap? {
        val key = CacheKey(version, maxEdgePx)
        synchronized(lock) {
            cache[key]?.let { return it }
        }

        val decodedBitmap = decodeScreenAwareRawBitmap(context, version, maxEdgePx)
        val imageBitmap = decodedBitmap?.asImageBitmap()
        synchronized(lock) {
            // 新裁剪版本号落地时主动淘汰旧版本条目，防止过期大图滞留内存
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

    private fun decodeScreenAwareRawBitmap(
        context: Context,
        version: Long,
        maxEdgePx: Int,
    ): Bitmap? {
        val file = AppBackgroundManager.getCustomImageFile(context)
        if (!file.isFile || file.length() <= 0L) return null

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val srcMax = max(bounds.outWidth, bounds.outHeight)
            if (srcMax <= 0) return null

            val targetEdge = maxEdgePx.coerceIn(720, 1600)
            var sampleSize = 1
            while (srcMax / (sampleSize * 2) >= targetEdge) {
                sampleSize *= 2
            }

            if (sampleSize == 1) {
                AppBackgroundManager.getRawCustomBitmap(context, version)
            } else {
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                )
            }
        } catch (_: Throwable) {
            AppBackgroundManager.getRawCustomBitmap(context, version)
        }
    }
}

/**
 * 全屏全局壁纸层（Layer 0）：
 * - 支持默认纯净无色液态背景（中性渐变与柔和环境光晕）及相册自定义清晰原图；
 * - 若传入 [wallBackdrop]，自动挂载 `Modifier.layerBackdrop(wallBackdrop)` 供上层卡片光学折射采样。
 */
@Composable
fun LiquidWallpaperLayer(
    modifier: Modifier = Modifier,
    background: AppBackground = LocalAppBackground.current,
    isNight: Boolean = LocalIsNight.current,
    backgroundVersion: Long = LocalBackgroundVersion.current,
    frostedForTextPage: Boolean = false,
    wallBackdrop: LayerBackdrop? = null,
) {
    val windowBgColor = ClashLiquidTheme.colors.windowBackground
    val backdropModifier = if (wallBackdrop != null) {
        modifier.fillMaxSize().layerBackdrop(wallBackdrop)
    } else {
        modifier.fillMaxSize()
    }

    Box(
        modifier = backdropModifier.background(windowBgColor)
    ) {
        when (background) {
            AppBackground.CustomImage -> {
                CustomPhotoWallpaper(
                    isNight = isNight,
                    backgroundVersion = backgroundVersion,
                    frostedForTextPage = frostedForTextPage,
                )
            }

            AppBackground.Default -> {
                DefaultLiquidWallpaper(
                    isNight = isNight,
                    frostedForTextPage = frostedForTextPage,
                )
            }
        }
    }
}

@Composable
private fun CustomPhotoWallpaper(
    isNight: Boolean,
    backgroundVersion: Long,
    frostedForTextPage: Boolean,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenMaxEdgePx = remember(configuration.screenWidthDp, configuration.screenHeightDp, density) {
        with(density) {
            max(configuration.screenWidthDp.dp.roundToPx(), configuration.screenHeightDp.dp.roundToPx())
                .coerceAtLeast(1080)
        }
    }

    val initialCached = remember(backgroundVersion, screenMaxEdgePx) {
        WallpaperBitmapCache.peek(backgroundVersion, screenMaxEdgePx)
    }
    val imageBitmap by produceState(
        initialValue = initialCached,
        keys = arrayOf<Any>(backgroundVersion, screenMaxEdgePx),
    ) {
        val cached = WallpaperBitmapCache.peek(
            version = backgroundVersion,
            maxEdgePx = screenMaxEdgePx,
        )
        if (cached != null) {
            value = cached
        } else {
            value = withContext(Dispatchers.IO) {
                WallpaperBitmapCache.load(
                    context = context.applicationContext,
                    version = backgroundVersion,
                    maxEdgePx = screenMaxEdgePx,
                )
            }
        }
    }

    // 中性透明日夜薄纱（零模糊）：既保留原图清晰细节，又让前景文字在浅/深模式下自然可读
    val veilColor = remember(frostedForTextPage, isNight) {
        when {
            frostedForTextPage && isNight -> Color(0xB40B0E14)
            frostedForTextPage && !isNight -> Color(0xA6F4F7FA)
            isNight -> Color(0x5C0B0E14)
            else -> Color(0x34F4F7FA)
        }
    }

    imageBitmap?.let { bitmap ->
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(veilColor)
        )
    }
}

@Composable
private fun DefaultLiquidWallpaper(
    isNight: Boolean,
    frostedForTextPage: Boolean,
) {
    val paletteColors = remember(isNight) {
        AppBackground.Default.paletteColors(isNight).map { Color(it) }
    }
    if (paletteColors.isEmpty()) return

    val topGlowColor = remember(isNight) {
        if (isNight) Color(0x36CBD5E1) else Color(0xB8FFFFFF)
    }
    val midAccentGlowColor = remember(isNight) {
        if (isNight) Color(0x1EE2E8F0) else Color(0x4CFFFFFF)
    }
    val bottomGlowColor = remember(isNight) {
        if (isNight) Color(0x2A94A3B8) else Color(0x52C8D3E4)
    }
    val textVeilColor = if (isNight) Color(0x2E0B0E14) else Color(0x38FFFFFF)

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawRect(
            brush = Brush.linearGradient(
                colors = paletteColors,
                start = Offset.Zero,
                end = Offset(w, h),
            )
        )

        val radius = max(w, h) * 0.62f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(topGlowColor, Color.Transparent),
                center = Offset(w * 0.18f, h * 0.14f),
                radius = radius,
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(midAccentGlowColor, Color.Transparent),
                center = Offset(w * 0.78f, h * 0.28f),
                radius = radius * 0.78f,
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(bottomGlowColor, Color.Transparent),
                center = Offset(w * 0.85f, h * 0.82f),
                radius = radius,
            )
        )

        if (frostedForTextPage) {
            drawRect(color = textVeilColor)
        }
    }
}

/**
 * 标准三层 Backdrop 液态玻璃根容器：
 * - Layer 0：全局壁纸层（挂载 `wallBackdrop`，供首页/卡片独立采样壁纸）；
 * - Layer 1：页面导航内容层（与壁纸共同包裹进 `contentBackdrop`，供上层悬浮 Chrome 与浮层实时光学折射）；
 * - Layer 2/3：[overlay] 浮层插槽（顶栏、底部液态导航栏、Toast、模态弹窗），直接通过
 *   [LocalWallBackdrop] 与 [LocalContentBackdrop] 读取采样源，彻底杜绝自采样递归。
 */
@Composable
fun LiquidBackdropContainer(
    modifier: Modifier = Modifier,
    frostedForTextPage: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallLayerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val contentLayerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null

    val providedWallBackdrop = wallLayerBackdrop ?: emptyBackdrop()
    val providedContentBackdrop = contentLayerBackdrop ?: emptyBackdrop()

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 0 + Layer 1：仅在启用完整实时光学折射档位（API 33+）时录制 Backdrop；
        // content() 位于 contentLayerBackdrop 录制子树内部，因此将其 LocalContentBackdrop 安全收敛为
        // 已录制完成的 wallBackdrop，彻底杜绝内容页内的 LiquidTopBar / clashLiquidGlass 触发自采样递归。
        CompositionLocalProvider(
            LocalWallBackdrop provides providedWallBackdrop,
            LocalContentBackdrop provides providedWallBackdrop,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (contentLayerBackdrop != null) {
                            Modifier.layerBackdrop(contentLayerBackdrop)
                        } else {
                            Modifier
                        }
                    )
            ) {
                LiquidWallpaperLayer(
                    frostedForTextPage = frostedForTextPage,
                    wallBackdrop = wallLayerBackdrop,
                )
                content()
            }
        }

        // Layer 2 & Layer 3：悬浮导航栏、Toast 与模态对话框，位于录制容器之外，安全采样完整 contentBackdrop
        CompositionLocalProvider(
            LocalWallBackdrop provides providedWallBackdrop,
            LocalContentBackdrop provides providedContentBackdrop,
        ) {
            overlay()
        }
    }
}
