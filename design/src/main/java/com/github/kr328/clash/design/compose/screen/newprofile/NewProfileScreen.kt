package com.github.kr328.clash.design.compose.screen.newprofile

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.SquircleShape
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.ProfileProvider
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val QrLaunchDebounceMs = 800L
private val NewProfileContentMaxWidth = 680.dp

private class ExternalProviderIconCache(maxEntries: Int = 48) {
    private val cache = LruCache<String, ImageBitmap>(maxEntries)

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

@Immutable
private sealed interface ExternalIconState {
    data object Loading : ExternalIconState
    data class Loaded(val bitmap: ImageBitmap) : ExternalIconState
    data object Fallback : ExternalIconState
}

/**
 * 可复用的 Compose “新建配置” 页面入口（供 [com.github.kr328.clash.design.NewProfileDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 提供方数量 ≤ 5（常见 3 项内置提供方）时使用完整折射 [LiquidGlassCard]，超过 5 项时自动切换为 [LightweightGlassCard] 保障 120Hz 滚动性能；
 * - 外部提供方图标在 `Dispatchers.Default` 异步解码并缓存为 [ImageBitmap]，避免滚动期主线程光栅化；
 * - 支持单击创建/扫码及长按外部提供方查看系统应用详情，完整兼容 TV/D-Pad 焦点与 `WindowInsets.safeDrawing`。
 */
@Composable
fun NewProfileScreen(
    providers: List<ProfileProvider>,
    onBackClick: () -> Unit,
    onProviderClick: (ProfileProvider) -> Unit,
    onExternalLongClick: (ProfileProvider.External) -> Unit,
    modifier: Modifier = Modifier,
    onImportFromClipboardClick: () -> Unit = {},
) {
    val colors = ClashLiquidTheme.colors
    val iconCache = remember { ExternalProviderIconCache() }
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    // 扫码入口防连点节流时间戳，避免连续点击拉起多个相机扫码页
    var lastQrLaunchElapsedMs by remember { mutableLongStateOf(0L) }

    val builtInProviders = remember(providers) {
        providers.filter { it !is ProfileProvider.External }
    }
    val externalProviders = remember(providers) {
        providers.filterIsInstance<ProfileProvider.External>()
    }
    val useRealtimeGlassCard = providers.size + 1 <= 5

    // 采集滚动列表层，供悬浮液态顶栏实时折射下方卡片
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (localScrollBackdrop != null) {
                        Modifier.layerBackdrop(localScrollBackdrop)
                    } else {
                        Modifier
                    }
                ),
            contentPadding = PaddingValues(
                start = startInset + 16.dp,
                end = endInset + 16.dp,
                top = topBarClearance + 8.dp,
                bottom = bottomClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(
                items = builtInProviders,
                key = { index, provider -> providerStableKey(provider, index) },
            ) { _, provider ->
                ProfileProviderRowCard(
                    provider = provider,
                    iconCache = iconCache,
                    useRealtimeGlassCard = useRealtimeGlassCard,
                    onClick = {
                        if (provider is ProfileProvider.QR) {
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastQrLaunchElapsedMs < QrLaunchDebounceMs) return@ProfileProviderRowCard
                            lastQrLaunchElapsedMs = now
                        }
                        onProviderClick(provider)
                    },
                    onLongClick = null,
                    modifier = Modifier
                        .widthIn(max = NewProfileContentMaxWidth)
                        .fillMaxWidth(),
                )
            }

            // 快捷“从剪贴板导入”入口，方便用户复制订阅链接或 clash:// 链接后一键导入
            item(key = "builtin:clipboard") {
                ClipboardImportRowCard(
                    useRealtimeGlassCard = useRealtimeGlassCard,
                    onClick = onImportFromClipboardClick,
                    modifier = Modifier
                        .widthIn(max = NewProfileContentMaxWidth)
                        .fillMaxWidth(),
                )
            }

            if (externalProviders.isNotEmpty()) {
                item(key = "header:external") {
                    Text(
                        text = stringResource(R.string.external),
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp,
                        ),
                        modifier = Modifier
                            .widthIn(max = NewProfileContentMaxWidth)
                            .fillMaxWidth()
                            .padding(start = 10.dp, top = 8.dp, bottom = 2.dp),
                    )
                }

                itemsIndexed(
                    items = externalProviders,
                    key = { index, provider -> providerStableKey(provider, index) },
                ) { _, provider ->
                    ProfileProviderRowCard(
                        provider = provider,
                        iconCache = iconCache,
                        useRealtimeGlassCard = useRealtimeGlassCard,
                        onClick = { onProviderClick(provider) },
                        onLongClick = { onExternalLongClick(provider) },
                        modifier = Modifier
                            .widthIn(max = NewProfileContentMaxWidth)
                            .fillMaxWidth(),
                    )
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = stringResource(R.string.create_profile),
                onBackClick = onBackClick,
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

private fun providerStableKey(provider: ProfileProvider, index: Int): String {
    return when (provider) {
        is ProfileProvider.File -> "builtin:file"
        is ProfileProvider.Url -> "builtin:url"
        is ProfileProvider.QR -> "builtin:qr"
        is ProfileProvider.External -> {
            val component = provider.intent.component?.flattenToShortString()
            if (component != null) {
                "ext:$component:$index"
            } else {
                "ext:${provider.name}:${provider.summary}:$index"
            }
        }
    }
}

@Composable
private fun ClipboardImportRowCard(
    useRealtimeGlassCard: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val cardShape = ContinuousRoundedCornerShape(20.dp)
    val interactionSource = remember { MutableInteractionSource() }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 68.dp)
                .clip(cardShape)
                .liquidPressHighlight(
                    interactionSource = interactionSource,
                    shape = cardShape,
                )
                .focusable(interactionSource = interactionSource)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconBadge(
                icon = Icons.Rounded.ContentPaste,
                size = 40.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.import_from_clipboard),
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.import_from_clipboard_summary),
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }

    if (useRealtimeGlassCard) {
        LiquidGlassCard(
            shape = cardShape,
            contentPadding = PaddingValues(0.dp),
            modifier = modifier,
        ) {
            rowContent()
        }
    } else {
        LightweightGlassCard(
            shape = cardShape,
            contentPadding = PaddingValues(0.dp),
            modifier = modifier,
        ) {
            rowContent()
        }
    }
}

@Composable
private fun ProfileProviderRowCard(
    provider: ProfileProvider,
    iconCache: ExternalProviderIconCache,
    useRealtimeGlassCard: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val cardShape = ContinuousRoundedCornerShape(20.dp)
    val interactionSource = remember { MutableInteractionSource() }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 68.dp)
                .clip(cardShape)
                .liquidPressHighlight(
                    interactionSource = interactionSource,
                    shape = cardShape,
                )
                .focusable(interactionSource = interactionSource)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderLeadingIcon(
                provider = provider,
                iconCache = iconCache,
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = provider.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (provider.summary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = provider.summary,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }

    if (useRealtimeGlassCard) {
        LiquidGlassCard(
            shape = cardShape,
            contentPadding = PaddingValues(0.dp),
            modifier = modifier,
        ) {
            rowContent()
        }
    } else {
        LightweightGlassCard(
            shape = cardShape,
            contentPadding = PaddingValues(0.dp),
            modifier = modifier,
        ) {
            rowContent()
        }
    }
}

@Composable
private fun ProviderLeadingIcon(
    provider: ProfileProvider,
    iconCache: ExternalProviderIconCache,
) {
    when (provider) {
        is ProfileProvider.File -> {
            LiquidIconBadge(
                painter = painterResource(R.drawable.ic_baseline_attach_file),
                size = 40.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
        }

        is ProfileProvider.Url -> {
            LiquidIconBadge(
                painter = painterResource(R.drawable.ic_baseline_cloud_download),
                size = 40.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
        }

        is ProfileProvider.QR -> {
            LiquidIconBadge(
                painter = painterResource(R.drawable.baseline_qr_code_scanner),
                size = 40.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
        }

        is ProfileProvider.External -> {
            ExternalProviderIcon(
                provider = provider,
                iconCache = iconCache,
            )
        }
    }
}

@Composable
private fun ExternalProviderIcon(
    provider: ProfileProvider.External,
    iconCache: ExternalProviderIconCache,
) {
    val colors = ClashLiquidTheme.colors
    val drawable = provider.icon
    if (drawable == null) {
        LiquidIconBadge(
            painter = painterResource(R.drawable.ic_baseline_extension),
            size = 40.dp,
            glyphScale = 0.54f,
            tone = LiquidBadgeTone.Neutral,
            shape = LiquidBadgeShape.Squircle,
        )
        return
    }

    val density = LocalDensity.current
    val iconSizePx = remember(density) {
        with(density) { 40.dp.roundToPx().coerceIn(48, 192) }
    }
    val cacheKey = remember(provider, iconSizePx) {
        val base = provider.intent.component?.flattenToShortString()
            ?: "${provider.name}|${provider.summary}"
        "$base@$iconSizePx"
    }
    val cachedBitmap = remember(cacheKey, iconCache) { iconCache.get(cacheKey) }
    val initialState: ExternalIconState = if (cachedBitmap != null) {
        ExternalIconState.Loaded(cachedBitmap)
    } else {
        ExternalIconState.Loading
    }

    val decodeState by produceState(
        initialValue = initialState,
        key1 = cacheKey,
        key2 = drawable,
    ) {
        val hit = iconCache.get(cacheKey)
        if (hit != null) {
            value = ExternalIconState.Loaded(hit)
            return@produceState
        }
        value = ExternalIconState.Loading
        val decoded = withContext(Dispatchers.Default) {
            iconCache.get(cacheKey) ?: runCatching {
                val safeDrawable = drawable.constantState?.newDrawable()?.mutate() ?: drawable
                safeDrawable
                    .toBitmap(width = iconSizePx, height = iconSizePx, config = Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            }.getOrNull()?.also { bmp ->
                iconCache.put(cacheKey, bmp)
            }
        }
        value = if (decoded != null) {
            ExternalIconState.Loaded(decoded)
        } else {
            ExternalIconState.Fallback
        }
    }

    when (val state = decodeState) {
        is ExternalIconState.Loaded -> {
            Image(
                bitmap = state.bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(SquircleShape()),
            )
        }

        ExternalIconState.Loading -> {
            val palette = ClashLiquidTheme.palette
            val glassEnabled = ClashLiquidTheme.glassTier != GlassRenderTier.Off
            val placeholderShape = SquircleShape()
            val borderBrush = remember(glassEnabled, palette, colors.cardBorder) {
                if (glassEnabled) {
                    Brush.linearGradient(
                        colors = listOf(palette.rimTop, palette.rimMid, palette.rimBottom),
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(colors.cardBorder, colors.cardBorder),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(placeholderShape)
                    .background(
                        if (glassEnabled) palette.fillTop else colors.surfaceVariant.copy(alpha = 0.65f)
                    )
                    .border(
                        width = 0.6.dp,
                        brush = borderBrush,
                        shape = placeholderShape,
                    ),
            )
        }

        ExternalIconState.Fallback -> {
            LiquidIconBadge(
                painter = painterResource(R.drawable.ic_baseline_extension),
                size = 40.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Neutral,
                shape = LiquidBadgeShape.Squircle,
            )
        }
    }
}
