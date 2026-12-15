package com.github.kr328.clash.design.compose.screen.newprofile

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.SquircleShape
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.model.ProfileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 * - 列表项严格使用 [LightweightGlassCard] 与稳定 `key`，遵守 120Hz 性能红线；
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
) {
    val colors = ClashLiquidTheme.colors
    val iconCache = remember { ExternalProviderIconCache() }
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    val firstExternalIndex = remember(providers) {
        providers.indexOfFirst { it is ProfileProvider.External }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = startInset + 16.dp,
                end = endInset + 16.dp,
                top = topBarClearance + 8.dp,
                bottom = bottomClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(
                items = providers,
                key = { index, provider -> providerStableKey(provider, index) },
            ) { index, provider ->
                if (index == firstExternalIndex && index > 0) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.external),
                            color = colors.primary,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                            ),
                            modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 10.dp),
                        )
                        ProfileProviderRowCard(
                            provider = provider,
                            iconCache = iconCache,
                            onClick = { onProviderClick(provider) },
                            onLongClick = if (provider is ProfileProvider.External) {
                                { onExternalLongClick(provider) }
                            } else {
                                null
                            },
                        )
                    }
                } else {
                    ProfileProviderRowCard(
                        provider = provider,
                        iconCache = iconCache,
                        onClick = { onProviderClick(provider) },
                        onLongClick = if (provider is ProfileProvider.External) {
                            { onExternalLongClick(provider) }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        LiquidTopBar(
            title = stringResource(R.string.create_profile),
            onBackClick = onBackClick,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        )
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
private fun ProfileProviderRowCard(
    provider: ProfileProvider,
    iconCache: ExternalProviderIconCache,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val colors = ClashLiquidTheme.colors

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(20.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 68.dp)
                .focusable()
                .combinedClickable(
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
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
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
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(SquircleShape())
                    .background(colors.surfaceVariant.copy(alpha = 0.65f)),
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
