package com.github.kr328.clash.design.compose.screen.accesscontrol

import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.github.kr328.clash.common.compat.foreground
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuDivider
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuHeader
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuItem
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuOverlay
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassCheckbox
import com.github.kr328.clash.design.compose.components.LiquidGlassProgressBar
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.SquircleShape
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.AppInfoSort
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 访问控制应用列表使用的轻量级元数据模型（与 `Drawable` 图标解耦）：
 * 排序、过滤、搜索均在内存中瞬时完成，不再反复扫描 PackageManager 或批量解码数百个图标；
 * 图标由可见列表项按需在 `Dispatchers.IO` 懒加载并写入 LRU 缓存。
 */
@Immutable
data class AccessControlAppItem(
    val packageName: String,
    val label: String,
    val installTime: Long,
    val updateDate: Long,
    val isSystemApp: Boolean,
)

/**
 * 120Hz 应用图标内存缓存（默认 120 条目）：
 * 在 `Dispatchers.IO` 按需拉取并光栅化限定尺寸的 [ImageBitmap]，避免全量预加载与主线程解码卡顿。
 */
private class AppIconBitmapCache(maxEntries: Int = 120) {
    private val cache = LruCache<String, ImageBitmap>(maxEntries)

    fun get(cacheKey: String): ImageBitmap? = cache.get(cacheKey)

    fun put(cacheKey: String, bitmap: ImageBitmap) {
        cache.put(cacheKey, bitmap)
    }
}

private val AccessControlMaxContentWidth = 680.dp
private val AccessControlMenuRowShape = ContinuousRoundedCornerShape(10.dp)

@Immutable
private sealed interface AppIconState {
    data object Loading : AppIconState
    data class Loaded(val bitmap: ImageBitmap) : AppIconState
    data object Fallback : AppIconState
}

/**
 * 可复用的 Compose “访问控制应用列表” 页面入口（供 [com.github.kr328.clash.design.AccessControlDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 列表项严格使用 [LightweightGlassCard] + 稳定 `key = { it.packageName }` + `LruCache<String, ImageBitmap>(120)` 后台解码；
 * - 树内 200ms 防抖搜索覆盖层与主列表共享勾选集合，状态实时同步；
 * - 顶栏右上角「⋯」通过 [LiquidAnchoredMenuOverlay] 就近弹出液态玻璃悬浮菜单，完整保留全选/全不选/反选、
 *   系统应用过滤、4 项排序单选、倒序与剪贴板导入/导出。
 */
@Composable
fun AccessControlScreen(
    apps: List<AccessControlAppItem>,
    selectedPackages: Set<String>,
    isLoading: Boolean,
    filterSystemAppsChecked: Boolean,
    sort: AppInfoSort,
    reverse: Boolean,
    onBackClick: () -> Unit,
    onTogglePackage: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onSelectInvert: () -> Unit,
    onFilterSystemAppsChange: (Boolean) -> Unit,
    onSortChange: (AppInfoSort) -> Unit,
    onReverseChange: (Boolean) -> Unit,
    onImportClipboard: () -> Unit,
    onExportClipboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconCache = remember { AppIconBitmapCache(maxEntries = 120) }
    val mainListState = rememberLazyListState()

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filteredApps by remember { mutableStateOf<List<AccessControlAppItem>>(emptyList()) }
    var searchPending by remember { mutableStateOf(false) }
    // 右上角「⋯」按钮根坐标矩形与当前展开锚点：非空即弹出锚点液态玻璃悬浮菜单
    var moreButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var menuAnchorBounds by remember { mutableStateOf<Rect?>(null) }

    val layoutDirection = LocalLayoutDirection.current
    // 根部仅读取 systemBars + displayCutout（不含 ime），键盘避让下沉到列表容器的 imePadding()，避免键盘动画每帧重组整页
    val rootSafeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val safePadding = rootSafeInsets.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    // 采集应用列表与搜索结果滚动层，供常规顶栏与搜索顶栏实时折射下方内容
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    BackHandler(enabled = searchActive) {
        searchActive = false
        searchQuery = ""
    }

    LaunchedEffect(searchActive, searchQuery, apps) {
        if (!searchActive) {
            filteredApps = emptyList()
            searchPending = false
            return@LaunchedEffect
        }
        val keyword = searchQuery
        if (keyword.isEmpty()) {
            filteredApps = emptyList()
            searchPending = false
            return@LaunchedEffect
        }
        searchPending = true
        delay(200)
        val matched = withContext(Dispatchers.Default) {
            apps.filter {
                it.label.contains(keyword, ignoreCase = true) ||
                    it.packageName.contains(keyword, ignoreCase = true)
            }
        }
        filteredApps = matched
        searchPending = false
    }

    // 进入搜索态时顶栏切换为搜索栏，自动收起可能打开的悬浮菜单
    LaunchedEffect(searchActive) {
        if (searchActive) {
            menuAnchorBounds = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (localScrollBackdrop != null) {
                        Modifier.layerBackdrop(localScrollBackdrop)
                    } else {
                        Modifier
                    }
                ),
        ) {
            if (searchActive) {
                SearchResultsContent(
                    query = searchQuery,
                    pending = searchPending,
                    filteredApps = filteredApps,
                    selectedPackages = selectedPackages,
                    iconCache = iconCache,
                    contentPadding = PaddingValues(
                        start = startInset + 16.dp,
                        end = endInset + 16.dp,
                        top = topBarClearance + 8.dp,
                        bottom = bottomClearance,
                    ),
                    onTogglePackage = onTogglePackage,
                )
            } else {
                MainAppListContent(
                    apps = apps,
                    selectedPackages = selectedPackages,
                    isLoading = isLoading,
                    listState = mainListState,
                    iconCache = iconCache,
                    contentPadding = PaddingValues(
                        start = startInset + 16.dp,
                        end = endInset + 16.dp,
                        top = topBarClearance + 8.dp,
                        bottom = bottomClearance,
                    ),
                    onTogglePackage = onTogglePackage,
                )
            }
        }

        if (isLoading && apps.isNotEmpty() && !searchActive) {
            LiquidGlassProgressBar(
                progress = null,
                height = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topBarClearance)
                    .padding(horizontal = 32.dp),
            )
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            if (searchActive) {
                SearchLiquidTopBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onCloseClick = {
                        searchActive = false
                        searchQuery = ""
                    },
                    backdrop = topBarBackdrop,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(rootSafeInsets.only(WindowInsetsSides.Horizontal)),
                )
            } else {
                val visibleSelectedCount = remember(apps, selectedPackages) {
                    apps.count { it.packageName in selectedPackages }
                }
                val hiddenSelectedCount = (selectedPackages.size - visibleSelectedCount).coerceAtLeast(0)
                // 分子严格对应当前可见列表内的已选数量，存在被过滤隐藏的已选项时用 (+N) 额外注明，避免出现 45 / 32
                val subtitle = if (!isLoading && apps.isNotEmpty()) {
                    if (hiddenSelectedCount > 0) {
                        "$visibleSelectedCount / ${apps.size} (+$hiddenSelectedCount)"
                    } else {
                        "$visibleSelectedCount / ${apps.size}"
                    }
                } else {
                    null
                }
                LiquidTopBar(
                    title = stringResource(R.string.access_control_packages),
                    subtitle = subtitle,
                    onBackClick = onBackClick,
                    actions = {
                        LiquidIconButton(
                            icon = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.search),
                            onClick = { searchActive = true },
                            size = 40.dp,
                            useGlassBackground = false,
                        )
                        LiquidIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.more),
                            onClick = { menuAnchorBounds = moreButtonBounds },
                            size = 40.dp,
                            useGlassBackground = false,
                            // 挂在 LiquidIconButton 外层 48dp 容器上，处于内部按压缩放 graphicsLayer 之前
                            modifier = Modifier.onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    moreButtonBounds = coords.boundsInRoot()
                                }
                            },
                        )
                    },
                    backdrop = topBarBackdrop,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(rootSafeInsets.only(WindowInsetsSides.Horizontal)),
                )
            }
        }

        // 右上角「⋯」液态玻璃锚点悬浮菜单（挂载到 Layer 3，样式与 ProxyMenuOverlay 一致）
        AccessControlMenuOverlay(
            expanded = menuAnchorBounds != null,
            anchorBounds = menuAnchorBounds,
            filterSystemAppsChecked = filterSystemAppsChecked,
            sort = sort,
            reverse = reverse,
            onDismiss = { menuAnchorBounds = null },
            onSelectAll = onSelectAll,
            onSelectNone = onSelectNone,
            onSelectInvert = onSelectInvert,
            onFilterSystemAppsChange = onFilterSystemAppsChange,
            onSortChange = onSortChange,
            onReverseChange = onReverseChange,
            onImportClipboard = onImportClipboard,
            onExportClipboard = onExportClipboard,
        )
    }
}

@Composable
private fun SearchLiquidTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onCloseClick: () -> Unit,
    backdrop: Backdrop = LocalContentBackdrop.current,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LiquidTopBar(
        titleContent = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.keyword),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = colors.textPrimary,
                        fontSize = 15.5.sp,
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { focusManager.clearFocus() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
        },
        navigationIcon = {
            LiquidIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.close),
                onClick = onCloseClick,
                size = 40.dp,
                useGlassBackground = false,
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                LiquidIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    onClick = { onQueryChange("") },
                    size = 38.dp,
                    iconSize = 19.dp,
                    useGlassBackground = false,
                )
            }
        },
        wrapTitleInCapsule = true,
        backdrop = backdrop,
        modifier = modifier,
    )
}

@Composable
private fun MainAppListContent(
    apps: List<AccessControlAppItem>,
    selectedPackages: Set<String>,
    isLoading: Boolean,
    listState: LazyListState,
    iconCache: AppIconBitmapCache,
    contentPadding: PaddingValues,
    onTogglePackage: (String) -> Unit,
) {
    val colors = ClashLiquidTheme.colors

    when {
        isLoading && apps.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassCard(
                    shape = ContinuousRoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            strokeWidth = 2.4.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.loading),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        apps.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassCard(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.empty_list),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        else -> {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = contentPadding,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = apps,
                    key = { it.packageName },
                ) { app ->
                    val isSelected = app.packageName in selectedPackages
                    AppRowCard(
                        app = app,
                        isSelected = isSelected,
                        iconCache = iconCache,
                        onToggle = { onTogglePackage(app.packageName) },
                        modifier = Modifier
                            .widthIn(max = AccessControlMaxContentWidth)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultsContent(
    query: String,
    pending: Boolean,
    filteredApps: List<AccessControlAppItem>,
    selectedPackages: Set<String>,
    iconCache: AppIconBitmapCache,
    contentPadding: PaddingValues,
    onTogglePackage: (String) -> Unit,
) {
    val colors = ClashLiquidTheme.colors

    when {
        query.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassCard(
                    shape = ContinuousRoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.keyword),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        pending && filteredApps.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                // 搜索防抖等待时使用完整折射玻璃卡承托进度指示器，避免裸露在壁纸上
                LiquidGlassCard(
                    shape = ContinuousRoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(18.dp),
                ) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        strokeWidth = 2.4.dp,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }

        filteredApps.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassCard(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.search_no_results),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = contentPadding,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = filteredApps,
                    key = { it.packageName },
                ) { app ->
                    val isSelected = app.packageName in selectedPackages
                    AppRowCard(
                        app = app,
                        isSelected = isSelected,
                        iconCache = iconCache,
                        onToggle = { onTogglePackage(app.packageName) },
                        modifier = Modifier
                            .widthIn(max = AccessControlMaxContentWidth)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AppRowCard(
    app: AccessControlAppItem,
    isSelected: Boolean,
    iconCache: AppIconBitmapCache,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val cardShape = ContinuousRoundedCornerShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }

    LightweightGlassCard(
        shape = cardShape,
        selected = isSelected,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 66.dp)
                .clip(cardShape)
                .liquidPressHighlight(
                    interactionSource = interactionSource,
                    shape = cardShape,
                )
                .focusable(interactionSource = interactionSource)
                .toggleable(
                    value = isSelected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                )
                .padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CachedAppIcon(
                packageName = app.packageName,
                iconCache = iconCache,
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = app.label,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = app.packageName,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            LiquidGlassCheckbox(
                checked = isSelected,
                onCheckedChange = null,
            )
        }
    }
}

@Composable
private fun CachedAppIcon(
    packageName: String,
    iconCache: AppIconBitmapCache,
) {
    val colors = ClashLiquidTheme.colors
    val appContext = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val iconSizePx = remember(density) {
        with(density) { 42.dp.roundToPx().coerceIn(48, 192) }
    }
    val cacheKey = remember(packageName, iconSizePx) {
        "$packageName@$iconSizePx"
    }
    val cachedBitmap = remember(cacheKey, iconCache) {
        iconCache.get(cacheKey)
    }
    val initialState: AppIconState = if (cachedBitmap != null) {
        AppIconState.Loaded(cachedBitmap)
    } else {
        AppIconState.Loading
    }

    val decodeState by produceState(
        initialValue = initialState,
        key1 = cacheKey,
    ) {
        val hit = iconCache.get(cacheKey)
        if (hit != null) {
            value = AppIconState.Loaded(hit)
            return@produceState
        }
        value = AppIconState.Loading
        // 仅在列表项进入可视区时于 IO 线程按需读取并光栅化应用图标，避免全量预加载数百个 Drawable
        val decoded = withContext(Dispatchers.IO) {
            iconCache.get(cacheKey) ?: runCatching {
                val drawable = appContext.packageManager.getApplicationIcon(packageName).foreground()
                val safeDrawable = drawable.constantState?.newDrawable()?.mutate() ?: drawable
                safeDrawable
                    .toBitmap(width = iconSizePx, height = iconSizePx, config = Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            }.getOrNull()?.also { bmp ->
                iconCache.put(cacheKey, bmp)
            }
        }
        value = if (decoded != null) {
            AppIconState.Loaded(decoded)
        } else {
            AppIconState.Fallback
        }
    }

    when (val state = decodeState) {
        is AppIconState.Loaded -> {
            Image(
                bitmap = state.bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(42.dp)
                    .clip(SquircleShape()),
            )
        }

        AppIconState.Loading -> {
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
                    .size(42.dp)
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

        AppIconState.Fallback -> {
            LiquidIconBadge(
                painter = painterResource(R.drawable.ic_baseline_apps),
                size = 42.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Neutral,
                shape = LiquidBadgeShape.Squircle,
            )
        }
    }
}

/**
 * 访问控制页右上角「⋯」锚点液态玻璃悬浮菜单：
 * - 复用 [LiquidAnchoredMenuOverlay]（内建滚动，不嵌套额外滚动容器），与 `ProxyMenuOverlay` 视觉参数一致；
 * - 批量选择与剪贴板导入/导出执行后自动关闭；过滤、排序与倒序保持展开便于连续调节，状态随页面重组实时刷新。
 */
@Composable
private fun AccessControlMenuOverlay(
    expanded: Boolean,
    anchorBounds: Rect?,
    filterSystemAppsChecked: Boolean,
    sort: AppInfoSort,
    reverse: Boolean,
    onDismiss: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onSelectInvert: () -> Unit,
    onFilterSystemAppsChange: (Boolean) -> Unit,
    onSortChange: (AppInfoSort) -> Unit,
    onReverseChange: (Boolean) -> Unit,
    onImportClipboard: () -> Unit,
    onExportClipboard: () -> Unit,
) {
    // 显式用 State 桥接实时筛选/排序状态与回调，确保菜单展开期间连续点击时在 Layer 3 立即触发快照重组
    val filterState = rememberUpdatedState(filterSystemAppsChecked)
    val sortState = rememberUpdatedState(sort)
    val reverseState = rememberUpdatedState(reverse)
    val onSelectAllState = rememberUpdatedState(onSelectAll)
    val onSelectNoneState = rememberUpdatedState(onSelectNone)
    val onSelectInvertState = rememberUpdatedState(onSelectInvert)
    val onFilterChangeState = rememberUpdatedState(onFilterSystemAppsChange)
    val onSortChangeState = rememberUpdatedState(onSortChange)
    val onReverseChangeState = rememberUpdatedState(onReverseChange)
    val onImportClipboardState = rememberUpdatedState(onImportClipboard)
    val onExportClipboardState = rememberUpdatedState(onExportClipboard)

    LiquidAnchoredMenuOverlay(
        expanded = expanded,
        anchorBounds = anchorBounds,
        onDismiss = onDismiss,
        minWidth = 228.dp,
        maxWidth = 272.dp,
    ) { dismiss ->
        val currentFilterChecked = filterState.value
        val currentSort = sortState.value
        val currentReverse = reverseState.value

        // 分组 1：批量选择（点击后关闭菜单）
        LiquidAnchoredMenuItem(
            text = stringResource(R.string.select_all),
            onClick = {
                dismiss()
                onSelectAllState.value.invoke()
            },
        )
        LiquidAnchoredMenuItem(
            text = stringResource(R.string.select_none),
            onClick = {
                dismiss()
                onSelectNoneState.value.invoke()
            },
        )
        LiquidAnchoredMenuItem(
            text = stringResource(R.string.select_invert),
            onClick = {
                dismiss()
                onSelectInvertState.value.invoke()
            },
        )

        LiquidAnchoredMenuDivider()

        // 分组 2：过滤（勾选表示隐藏系统应用，保持菜单展开便于连续调节）
        LiquidAnchoredMenuHeader(title = stringResource(R.string.filter))
        AccessControlSelectableMenuRow(
            labelRes = R.string.hide_system_apps,
            checked = currentFilterChecked,
            role = Role.Checkbox,
            onClick = { onFilterChangeState.value.invoke(!currentFilterChecked) },
        )

        LiquidAnchoredMenuDivider()

        // 分组 3：排序与倒序（保持菜单展开便于连续调节）
        LiquidAnchoredMenuHeader(title = stringResource(R.string.sort))
        AccessControlSelectableMenuRow(
            labelRes = R.string.name,
            checked = currentSort == AppInfoSort.Label,
            role = Role.RadioButton,
            onClick = { onSortChangeState.value.invoke(AppInfoSort.Label) },
        )
        AccessControlSelectableMenuRow(
            labelRes = R.string.package_name,
            checked = currentSort == AppInfoSort.PackageName,
            role = Role.RadioButton,
            onClick = { onSortChangeState.value.invoke(AppInfoSort.PackageName) },
        )
        AccessControlSelectableMenuRow(
            labelRes = R.string.install_time,
            checked = currentSort == AppInfoSort.InstallTime,
            role = Role.RadioButton,
            onClick = { onSortChangeState.value.invoke(AppInfoSort.InstallTime) },
        )
        AccessControlSelectableMenuRow(
            labelRes = R.string.update_time,
            checked = currentSort == AppInfoSort.UpdateTime,
            role = Role.RadioButton,
            onClick = { onSortChangeState.value.invoke(AppInfoSort.UpdateTime) },
        )
        LiquidAnchoredMenuDivider()
        AccessControlSelectableMenuRow(
            labelRes = R.string.reverse,
            checked = currentReverse,
            role = Role.Checkbox,
            onClick = { onReverseChangeState.value.invoke(!currentReverse) },
        )

        LiquidAnchoredMenuDivider()

        // 分组 4：剪贴板导入 / 导出（点击后关闭菜单）
        LiquidAnchoredMenuHeader(title = stringResource(R.string.external))
        LiquidAnchoredMenuItem(
            text = stringResource(R.string.import_from_clipboard),
            onClick = {
                dismiss()
                onImportClipboardState.value.invoke()
            },
        )
        LiquidAnchoredMenuItem(
            text = stringResource(R.string.export_to_clipboard),
            onClick = {
                dismiss()
                onExportClipboardState.value.invoke()
            },
        )
    }
}

/**
 * 与 `ProxyMenuItemRow` 样式一致的勾选/单选菜单行（40dp 最小触控高度、10dp 圆角、右侧 16dp 对勾与 D-Pad 焦点反馈）。
 */
@Composable
private fun AccessControlSelectableMenuRow(
    @StringRes labelRes: Int,
    checked: Boolean,
    role: Role,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val accentColor = if (isNight) colors.onPrimaryContainer else colors.primary
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val rowHighlight = when {
        pressed -> accentColor.copy(alpha = if (isNight) 0.18f else 0.12f)
        focused -> accentColor.copy(alpha = if (isNight) 0.14f else 0.08f)
        else -> Color.Transparent
    }

    val selectionModifier = if (role == Role.Checkbox) {
        Modifier.toggleable(
            value = checked,
            interactionSource = interactionSource,
            indication = null,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
    } else {
        Modifier.selectable(
            selected = checked,
            interactionSource = interactionSource,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(AccessControlMenuRowShape)
            .background(rowHighlight)
            .focusable(interactionSource = interactionSource)
            .then(selectionModifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            color = if (checked) accentColor else colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (checked) {
            Icon(
                painter = painterResource(R.drawable.ic_ios_checkmark),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(16.dp))
        }
    }
}
