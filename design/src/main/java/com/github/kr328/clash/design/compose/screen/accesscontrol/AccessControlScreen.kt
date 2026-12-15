package com.github.kr328.clash.design.compose.screen.accesscontrol

import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.SquircleShape
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.model.AppInfo
import com.github.kr328.clash.design.model.AppInfoSort
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 120Hz 应用图标内存缓存（默认 120 条目）：
 * 在 `Dispatchers.Default` 异步解码并缓存限定尺寸的 [ImageBitmap]，避免滚动期间在主线程光栅化 `Drawable`。
 */
private class AppIconBitmapCache(maxEntries: Int = 120) {
    private val cache = LruCache<String, ImageBitmap>(maxEntries)

    fun get(packageName: String): ImageBitmap? = cache.get(packageName)

    fun put(packageName: String, bitmap: ImageBitmap) {
        cache.put(packageName, bitmap)
    }
}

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
 * - 树内液态玻璃菜单弹窗完整保留全选/全不选/反选、系统应用过滤（反向布尔语义）、4 项排序单选、倒序与剪贴板导入/导出。
 */
@Composable
fun AccessControlScreen(
    apps: List<AppInfo>,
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
    val colors = ClashLiquidTheme.colors
    val modalHostState = LocalLiquidModalHostState.current
    val iconCache = remember { AppIconBitmapCache(maxEntries = 120) }
    val mainListState = rememberLazyListState()

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filteredApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var searchPending by remember { mutableStateOf(false) }

    val filterState = rememberUpdatedState(filterSystemAppsChecked)
    val sortState = rememberUpdatedState(sort)
    val reverseState = rememberUpdatedState(reverse)

    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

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

    fun openMenuModal() {
        modalHostState.showCustom(cancellable = true) { backdrop, dismiss ->
            AccessControlMenuSurface(
                backdrop = backdrop,
                filterSystemAppsChecked = filterState.value,
                sort = sortState.value,
                reverse = reverseState.value,
                onSelectAll = {
                    dismiss()
                    onSelectAll()
                },
                onSelectNone = {
                    dismiss()
                    onSelectNone()
                },
                onSelectInvert = {
                    dismiss()
                    onSelectInvert()
                },
                onFilterSystemAppsChange = { checked ->
                    dismiss()
                    onFilterSystemAppsChange(checked)
                },
                onSortChange = { selectedSort ->
                    dismiss()
                    onSortChange(selectedSort)
                },
                onReverseChange = { reversed ->
                    dismiss()
                    onReverseChange(reversed)
                },
                onImportClipboard = {
                    dismiss()
                    onImportClipboard()
                },
                onExportClipboard = {
                    dismiss()
                    onExportClipboard()
                },
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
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

        if (isLoading && apps.isNotEmpty() && !searchActive) {
            LinearProgressIndicator(
                color = colors.primary,
                trackColor = colors.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topBarClearance)
                    .padding(horizontal = 32.dp)
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(ContinuousRoundedCornerShape(50)),
            )
        }

        if (searchActive) {
            SearchLiquidTopBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onCloseClick = {
                    searchActive = false
                    searchQuery = ""
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        } else {
            val subtitle = if (!isLoading && apps.isNotEmpty()) {
                "${selectedPackages.size} / ${apps.size}"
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
                        onClick = { openMenuModal() },
                        size = 40.dp,
                        useGlassBackground = false,
                    )
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

@Composable
private fun SearchLiquidTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onCloseClick: () -> Unit,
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
        modifier = modifier,
    )
}

@Composable
private fun MainAppListContent(
    apps: List<AppInfo>,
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
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LightweightGlassCard(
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
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.empty),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        else -> {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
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
    filteredApps: List<AppInfo>,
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
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LightweightGlassCard(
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
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 2.4.dp,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        filteredApps.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.empty),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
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
                    )
                }
            }
        }
    }
}

@Composable
private fun AppRowCard(
    app: AppInfo,
    isSelected: Boolean,
    iconCache: AppIconBitmapCache,
    onToggle: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(18.dp),
        selected = isSelected,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 66.dp)
                .focusable()
                .toggleable(
                    value = isSelected,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                )
                .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CachedAppIcon(
                app = app,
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

            Spacer(modifier = Modifier.width(8.dp))

            Checkbox(
                checked = isSelected,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    checkmarkColor = colors.onPrimary,
                    uncheckedColor = colors.textSecondary.copy(alpha = 0.7f),
                ),
            )
        }
    }
}

@Composable
private fun CachedAppIcon(
    app: AppInfo,
    iconCache: AppIconBitmapCache,
) {
    val colors = ClashLiquidTheme.colors
    val density = LocalDensity.current
    val iconSizePx = remember(density) {
        with(density) { 42.dp.roundToPx().coerceIn(48, 192) }
    }
    val cacheKey = remember(app.packageName, iconSizePx) {
        "${app.packageName}@$iconSizePx"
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
        key2 = app.icon,
    ) {
        val hit = iconCache.get(cacheKey)
        if (hit != null) {
            value = AppIconState.Loaded(hit)
            return@produceState
        }
        value = AppIconState.Loading
        val decoded = withContext(Dispatchers.Default) {
            iconCache.get(cacheKey) ?: runCatching {
                val safeDrawable = app.icon.constantState?.newDrawable()?.mutate() ?: app.icon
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
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(SquircleShape())
                    .background(colors.surfaceVariant.copy(alpha = 0.65f)),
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

@Composable
private fun AccessControlMenuSurface(
    backdrop: Backdrop,
    filterSystemAppsChecked: Boolean,
    sort: AppInfoSort,
    reverse: Boolean,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onSelectInvert: () -> Unit,
    onFilterSystemAppsChange: (Boolean) -> Unit,
    onSortChange: (AppInfoSort) -> Unit,
    onReverseChange: (Boolean) -> Unit,
    onImportClipboard: () -> Unit,
    onExportClipboard: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors

    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .widthIn(min = 280.dp, max = 380.dp)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .clashLiquidGlass(
                shape = ContinuousRoundedCornerShape(26.dp),
                backdrop = backdrop,
                spec = LiquidGlassSpecs.Modal,
            )
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 14.dp),
    ) {
        // 批量选择
        MenuActionRow(
            labelRes = R.string.select_all,
            onClick = onSelectAll,
        )
        MenuActionRow(
            labelRes = R.string.select_none,
            onClick = onSelectNone,
        )
        MenuActionRow(
            labelRes = R.string.select_invert,
            onClick = onSelectInvert,
        )

        MenuSectionDivider()

        // 过滤（保留反向布尔语义：勾选即隐藏系统应用）
        MenuSectionTitle(labelRes = R.string.filter)
        MenuCheckboxRow(
            labelRes = R.string.system_apps,
            checked = filterSystemAppsChecked,
            onToggle = { onFilterSystemAppsChange(!filterSystemAppsChecked) },
        )

        MenuSectionDivider()

        // 排序
        MenuSectionTitle(labelRes = R.string.sort)
        MenuRadioRow(
            labelRes = R.string.name,
            selected = sort == AppInfoSort.Label,
            onClick = { onSortChange(AppInfoSort.Label) },
        )
        MenuRadioRow(
            labelRes = R.string.package_name,
            selected = sort == AppInfoSort.PackageName,
            onClick = { onSortChange(AppInfoSort.PackageName) },
        )
        MenuRadioRow(
            labelRes = R.string.install_time,
            selected = sort == AppInfoSort.InstallTime,
            onClick = { onSortChange(AppInfoSort.InstallTime) },
        )
        MenuRadioRow(
            labelRes = R.string.update_time,
            selected = sort == AppInfoSort.UpdateTime,
            onClick = { onSortChange(AppInfoSort.UpdateTime) },
        )
        HorizontalDivider(
            thickness = 0.75.dp,
            color = colors.cardBorder.copy(alpha = 0.35f),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        MenuCheckboxRow(
            labelRes = R.string.reverse,
            checked = reverse,
            onToggle = { onReverseChange(!reverse) },
        )

        MenuSectionDivider()

        // 剪贴板导入 / 导出
        MenuSectionTitle(labelRes = R.string.external)
        MenuActionRow(
            labelRes = R.string.import_from_clipboard,
            onClick = onImportClipboard,
        )
        MenuActionRow(
            labelRes = R.string.export_to_clipboard,
            onClick = onExportClipboard,
        )
    }
}

@Composable
private fun MenuSectionDivider() {
    val colors = ClashLiquidTheme.colors
    HorizontalDivider(
        thickness = 0.75.dp,
        color = colors.cardBorder.copy(alpha = 0.5f),
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
    )
}

@Composable
private fun MenuSectionTitle(@StringRes labelRes: Int) {
    val colors = ClashLiquidTheme.colors
    Text(
        text = stringResource(labelRes),
        color = colors.primary,
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
        ),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
}

@Composable
private fun MenuActionRow(
    @StringRes labelRes: Int,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .focusable()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            color = colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuCheckboxRow(
    @StringRes labelRes: Int,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .focusable()
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            color = if (checked) colors.primary else colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(12.dp))
        if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun MenuRadioRow(
    @StringRes labelRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .focusable()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            color = if (selected) colors.primary else colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(12.dp))
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.primary,
                unselectedColor = colors.textSecondary.copy(alpha = 0.65f),
            ),
        )
    }
}
