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
 * 内存级相册壁纸 `ImageBitmap` LRU 缓存（最多保留 4 组 `(version, frosted, isNight, maxEdge)` 条目），
 * 避免主页（`frosted=false`）与二级纯文字页（`frosted=true`）互驱逐缓存，同时在版本升级后清理旧图。
 */
private object WallpaperBitmapCache {
    private const val MAX_ENTRIES = 4

    private data class CacheKey(
        val version: Long,
        val frosted: Boolean,
        val isNight: Boolean,
        val maxEdgePx: Int,
    )

    private val lock = Any()
    private val cache = object : LinkedHashMap<CacheKey, ImageBitmap>(6, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, ImageBitmap>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    fun peek(version: Long, frosted: Boolean, isNight: Boolean, maxEdgePx: Int): ImageBitmap? {
        synchronized(lock) {
            return cache[CacheKey(version, frosted, isNight, maxEdgePx)]
        }
    }

    fun load(
        context: Context,
        version: Long,
        frosted: Boolean,
        isNight: Boolean,
        maxEdgePx: Int,
    ): ImageBitmap? {
        val key = CacheKey(version, frosted, isNight, maxEdgePx)
        synchronized(lock) {
            cache[key]?.let { return it }
        }

        val decodedBitmap: Bitmap? = if (frosted) {
            AppBackgroundManager.getSoftGlassBitmap(context, isNight, version)
                ?: decodeScreenAwareRawBitmap(context, maxEdgePx)
        } else {
            decodeScreenAwareRawBitmap(context, maxEdgePx)
        }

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

    private fun decodeScreenAwareRawBitmap(context: Context, maxEdgePx: Int): Bitmap? {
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
                AppBackgroundManager.getRawCustomBitmap(context)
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
            AppBackgroundManager.getRawCustomBitmap(context)
        }
    }
}

/**
 * 全屏全局壁纸层（Layer 0）：
 * - 完整还原全部内置渐变预设（含对角渐变与柔和环境光晕）、护眼柔纸、AMOLED 纯黑极简与相册自定义图片；
 * - 若传入 [wallBackdrop]，自动挂载 `Modifier.layerBackdrop(wallBackdrop)` 供上层卡片折射采样。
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
            AppBackground.Default -> {
                // 使用主题默认窗口底色，保持与原版默认模式完全一致
            }

            AppBackground.PureMinimal -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isNight) Color.Black else Color.White)
                )
            }

            AppBackground.CustomImage -> {
                CustomPhotoWallpaper(
                    isNight = isNight,
                    backgroundVersion = backgroundVersion,
                    frostedForTextPage = frostedForTextPage,
                )
            }

            else -> {
                PresetGradientWallpaper(
                    background = background,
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

    val initialCached = remember(backgroundVersion, frostedForTextPage, isNight, screenMaxEdgePx) {
        WallpaperBitmapCache.peek(backgroundVersion, frostedForTextPage, isNight, screenMaxEdgePx)
    }
    val imageBitmap by produceState(
        initialValue = initialCached,
        keys = arrayOf<Any>(backgroundVersion, frostedForTextPage, isNight, screenMaxEdgePx),
    ) {
        val cached = WallpaperBitmapCache.peek(
            version = backgroundVersion,
            frosted = frostedForTextPage,
            isNight = isNight,
            maxEdgePx = screenMaxEdgePx,
        )
        if (cached != null) {
            value = cached
        } else {
            value = withContext(Dispatchers.IO) {
                WallpaperBitmapCache.load(
                    context = context.applicationContext,
                    version = backgroundVersion,
                    frosted = frostedForTextPage,
                    isNight = isNight,
                    maxEdgePx = screenMaxEdgePx,
                )
            }
        }
    }

    val veilColor = remember(frostedForTextPage, isNight) {
        when {
            frostedForTextPage && isNight -> Color(0xB60C1211)
            frostedForTextPage && !isNight -> Color(0xB0F6FAF9)
            isNight -> Color(0x5C0A100F)
            else -> Color(0x3AFAFCFB)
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
private fun PresetGradientWallpaper(
    background: AppBackground,
    isNight: Boolean,
    frostedForTextPage: Boolean,
) {
    val paletteColors = remember(background, isNight) {
        background.paletteColors(isNight).map { Color(it) }
    }
    if (paletteColors.isEmpty()) return

    val needsAmbientBloom = background != AppBackground.PureMinimal &&
        background != AppBackground.SoftPaper

    val topGlowColor = remember(background, isNight) {
        when (background) {
            AppBackground.MintMist -> if (isNight) Color(0x3414B8A6) else Color(0x78FFFFFF)
            AppBackground.OceanBreeze -> if (isNight) Color(0x3838BDF8) else Color(0x78FFFFFF)
            AppBackground.TwilightLavender -> if (isNight) Color(0x3CA78BFA) else Color(0x73FFFFFF)
            AppBackground.WarmPeach -> if (isNight) Color(0x36FB923C) else Color(0x78FFFFFF)
            else -> Color.Transparent
        }
    }
    val bottomGlowColor = remember(background, isNight) {
        when (background) {
            AppBackground.MintMist -> if (isNight) Color(0x2C10B981) else Color(0x486EE7B7)
            AppBackground.OceanBreeze -> if (isNight) Color(0x306366F1) else Color(0x447DD3FC)
            AppBackground.TwilightLavender -> if (isNight) Color(0x2EE879F9) else Color(0x44C4B5FD)
            AppBackground.WarmPeach -> if (isNight) Color(0x2EF472B6) else Color(0x46FDBA74)
            else -> Color.Transparent
        }
    }
    val textVeilColor = if (isNight) Color(0x2E0A0E0E) else Color(0x38FFFFFF)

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

        if (needsAmbientBloom) {
            val radius = max(w, h) * 0.62f
            if (topGlowColor != Color.Transparent) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlowColor, Color.Transparent),
                        center = Offset(w * 0.18f, h * 0.14f),
                        radius = radius,
                    )
                )
            }
            if (bottomGlowColor != Color.Transparent) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(bottomGlowColor, Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.82f),
                        radius = radius,
                    )
                )
            }
        }

        if (frostedForTextPage && background != AppBackground.PureMinimal) {
            drawRect(color = textVeilColor)
        }
    }
}

/**
 * 标准三层 Backdrop 液态玻璃根容器：
 * - Layer 0：全局壁纸层（挂载 `wallBackdrop`，供首页/卡片独立采样壁纸）；
 * - Layer 1：页面导航内容层（与壁纸共同包裹进 `contentBackdrop`，供上层悬浮 Chrome 与浮层实时模糊折射）；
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
        // Layer 0 + Layer 1：仅在启用实时模糊档位（API 31+ 且非 FrostedFallback/Off）时录制 Backdrop；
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
