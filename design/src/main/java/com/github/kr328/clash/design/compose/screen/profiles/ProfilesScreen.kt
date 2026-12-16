package com.github.kr328.clash.design.compose.screen.profiles

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpec
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.ProfileProvider
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.util.UUID

private val ProfilesHeaderToolbarHeight = 56.dp
private val ProfilesHeaderButtonSize = 36.dp
private val ProfilesEmbeddedBottomClearance = 96.dp
private val ProfilesContentMaxWidth = 680.dp

/**
 * 可复用的 Compose “配置文件列表”页面入口（供 `ProfilesDesign` 桥接与 Phase 6 `NavHost` 直接调用）：
 * - 顶部悬浮 36dp 圆形液态玻璃按钮（独立页返回 / 全部更新旋转同步 / 新建）采样
 *   `rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)`，杜绝自采样递归；
 * - 列表项采用零离屏绘制的 [ProfileCardItem] 保障 120Hz 满帧滚动；
 * - 顶栏「+」新建菜单与配置卡片「⋯」操作菜单统一挂载到 Layer 3，享受全屏实时背景折射与智能锚点定位。
 */
@Composable
fun ProfilesScreen(
    state: ProfilesUiState,
    actions: ProfilesScreenActions,
    modifier: Modifier = Modifier,
    updatingProfileUuids: Set<UUID> = emptySet(),
    externalProviders: List<ProfileProvider.External> = emptyList(),
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val themePalette = LocalLiquidPalette.current
    val glassTier = LocalGlassRenderTier.current
    val wallBackdrop = LocalWallBackdrop.current
    val layoutDirection = LocalLayoutDirection.current

    val usesRealtimeBackdrop = glassTier.usesRealtimeBackdrop
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val chromeBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        emptyBackdrop()
    }

    val chromePalette = themePalette
    val headerButtonSpec = remember(isNight) {
        LiquidGlassSpecs.FloatingButton.copy(
            refractionHeight = 11.dp,
            refractionAmount = 24.dp,
            shadowRadius = 10.dp,
            shadowAlpha = if (isNight) 0.14f else 0.08f,
        )
    }

    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val safeStart = safePadding.calculateStartPadding(layoutDirection)
    val safeEnd = safePadding.calculateEndPadding(layoutDirection)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val listState = rememberLazyListState()
    val hasProfiles = state.profiles.isNotEmpty()
    val isAtTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0
        }
    }
    val scrolledScrimAlpha by animateFloatAsState(
        targetValue = if (hasProfiles && !isAtTop) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "profiles_header_scrim_alpha",
    )

    // 新建配置浮层菜单锚点（顶栏「+」按钮或空态创建按钮）；非空即展开
    var createMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    // 单个配置项「⋯」菜单状态：仅记录 UUID 与锚点矩形，渲染时动态查最新快照与更新态
    var activeItemMenu by remember { mutableStateOf<Pair<UUID, Rect>?>(null) }
    val activeMenuProfile = remember(activeItemMenu, state.profiles) {
        val targetUuid = activeItemMenu?.first ?: return@remember null
        state.profiles.firstOrNull { it.uuid == targetUuid }
    }
    val activeMenuUpdating = activeMenuProfile != null && activeMenuProfile.uuid in updatingProfileUuids

    // 若当前已展开菜单的配置在后台被移除，自动清理菜单状态
    LaunchedEffect(activeItemMenu, activeMenuProfile) {
        if (activeItemMenu != null && activeMenuProfile == null) {
            activeItemMenu = null
        }
    }

    LaunchedEffect(state.scrollToTopToken) {
        if (state.scrollToTopToken > 0 && listState.layoutInfo.totalItemsCount > 0) {
            listState.animateScrollToItem(0)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 1（屏幕局部）：配置卡片列表或居中空态卡，录制至 localScrollBackdrop 供上方圆形液态按钮实时折射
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
            val listTopPadding = statusBarTop + ProfilesHeaderToolbarHeight + 6.dp
            val listBottomPadding = navBarBottom + if (state.embeddedInMain) {
                ProfilesEmbeddedBottomClearance
            } else {
                16.dp
            }

            if (!hasProfiles) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = safeStart + 24.dp,
                            end = safeEnd + 24.dp,
                            top = listTopPadding,
                            bottom = listBottomPadding,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidGlassCard(
                        shape = ContinuousRoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
                        modifier = Modifier.widthIn(max = 460.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LiquidIconBadge(
                                painter = painterResource(R.drawable.ic_outline_article),
                                contentDescription = null,
                                size = 44.dp,
                                glyphScale = 0.52f,
                                tone = LiquidBadgeTone.Neutral,
                                shape = LiquidBadgeShape.Squircle,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.no_profiles_yet),
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            var emptyCreateButtonBounds by remember { mutableStateOf(Rect.Zero) }
                            LiquidCapsuleButton(
                                text = stringResource(R.string.create_profile),
                                icon = Icons.Rounded.Add,
                                onClick = {
                                    actions.onOpenCreateMenu()
                                    createMenuAnchor = emptyCreateButtonBounds
                                },
                                emphasized = false,
                                backdrop = wallBackdrop,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    if (coords.isAttached) {
                                        emptyCreateButtonBounds = coords.boundsInRoot()
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = safeStart + 20.dp,
                        end = safeEnd + 20.dp,
                        top = listTopPadding,
                        bottom = listBottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = state.profiles,
                        key = { it.uuid },
                        contentType = { "profile_card" },
                    ) { item ->
                        ProfileCardItem(
                            profile = item,
                            currentTimeMillis = state.currentTimeMillis,
                            onClick = { actions.onProfileClick(item) },
                            onMenuClick = { anchorBounds ->
                                activeItemMenu = item.uuid to anchorBounds
                            },
                            modifier = Modifier
                                .widthIn(max = ProfilesContentMaxWidth)
                                .fillMaxWidth(),
                            isUpdating = item.uuid in updatingProfileUuids,
                        )
                    }
                }
            }
        }

        // Layer 2（屏幕局部 Chrome）：悬浮顶部栏与 36dp 圆形液态玻璃按钮；柔化滚动遮罩以消除顶栏下沿生硬接缝
        val maxScrimAlpha = when {
            glassTier == GlassRenderTier.Off -> if (isNight) 0.72f else 0.68f
            isNight -> 0.46f
            else -> 0.42f
        }
        val headerScrimBase = colors.windowBackground.copy(alpha = maxScrimAlpha * scrolledScrimAlpha)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to headerScrimBase,
                        0.45f to headerScrimBase.copy(alpha = headerScrimBase.alpha * 0.76f),
                        0.78f to headerScrimBase.copy(alpha = headerScrimBase.alpha * 0.32f),
                        1f to Color.Transparent,
                    )
                )
                .statusBarsPadding()
                .padding(start = safeStart, end = safeEnd),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = ProfilesContentMaxWidth)
                    .fillMaxWidth()
                    .height(ProfilesHeaderToolbarHeight)
                    .padding(
                        start = if (state.embeddedInMain) 20.dp else 10.dp,
                        end = 14.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!state.embeddedInMain) {
                    ProfilesCircleGlassButton(
                        iconRes = R.drawable.ic_baseline_arrow_back,
                        contentDescription = stringResource(R.string.navigate_up),
                        iconTint = colors.textPrimary,
                        backdrop = chromeBackdrop,
                        palette = chromePalette,
                        spec = headerButtonSpec,
                        onClick = actions.onBackClick,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Text(
                    text = stringResource(R.string.profiles),
                    color = colors.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (state.updatable) {
                    Spacer(modifier = Modifier.width(4.dp))
                    ProfilesUpdateAllCircleButton(
                        updating = state.allUpdating,
                        iconTint = colors.textPrimary,
                        backdrop = chromeBackdrop,
                        palette = chromePalette,
                        spec = headerButtonSpec,
                        onClick = actions.onUpdateAllClick,
                    )
                }

                var addButtonBounds by remember { mutableStateOf(Rect.Zero) }
                ProfilesCircleGlassButton(
                    iconRes = R.drawable.ic_baseline_add,
                    contentDescription = stringResource(R.string.create_profile),
                    iconTint = colors.textPrimary,
                    backdrop = chromeBackdrop,
                    palette = chromePalette,
                    spec = headerButtonSpec,
                    onVisualBoundsChanged = { addButtonBounds = it },
                    onClick = {
                        actions.onOpenCreateMenu()
                        createMenuAnchor = addButtonBounds
                    },
                )
            }
        }

        // 顶栏「+」/ 空态创建按钮的液态玻璃悬浮菜单（经由 Layer 3 渲染，压在底栏之上并实时折射背景）
        CreateProfileMenuOverlay(
            expanded = createMenuAnchor != null,
            anchorBounds = createMenuAnchor,
            externalProviders = externalProviders,
            onDismiss = { createMenuAnchor = null },
            onCreateFromFile = actions.onCreateFromFile,
            onCreateFromUrl = actions.onCreateFromUrl,
            onCreateFromQr = actions.onCreateFromQr,
            onImportFromClipboard = actions.onImportFromClipboard,
            onSelectExternalProvider = actions.onSelectExternalProvider,
            onExternalProviderLongClick = actions.onExternalProviderLongClick,
        )

        // 单个配置卡片「⋯」按钮的液态玻璃悬浮操作菜单（经由 Layer 3 渲染，锚定到触发按钮并自动避让底部边缘）
        ProfileItemMenuOverlay(
            profile = activeMenuProfile,
            isUpdating = activeMenuUpdating,
            anchorBounds = activeItemMenu?.second,
            onDismiss = { activeItemMenu = null },
            actions = actions,
        )
    }
}

@Composable
private fun ProfilesCircleGlassButton(
    iconRes: Int,
    contentDescription: String,
    iconTint: Color,
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: LiquidGlassSpec,
    onClick: () -> Unit,
    onVisualBoundsChanged: ((Rect) -> Unit)? = null,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "profiles_circle_btn_scale",
    )

    // 外层 48dp 最小触控热区，内层维持 36dp 视觉玻璃圆球；支持 TV/键盘 D-Pad 焦点描边环
    Box(
        modifier = Modifier
            .size(48.dp)
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ProfilesHeaderButtonSize)
                // 在按压缩放 graphicsLayer 之前采集根坐标系矩形，确保弹出菜单精准对齐未缩放的 36dp 圆球
                .then(
                    if (onVisualBoundsChanged != null) {
                        Modifier.onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                onVisualBoundsChanged(coords.boundsInRoot())
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clashLiquidGlass(
                    shape = CircleShape,
                    backdrop = backdrop,
                    palette = palette,
                    spec = spec,
                )
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 2.dp,
                            color = colors.primary.copy(alpha = 0.85f),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ProfilesUpdateAllCircleButton(
    updating: Boolean,
    iconTint: Color,
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: LiquidGlassSpec,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !updating) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "profiles_update_all_btn_scale",
    )

    val rotationDegrees = if (updating) {
        val infiniteTransition = rememberInfiniteTransition(label = "profiles_update_all_spin")
        val angle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "profiles_update_all_angle",
        )
        angle
    } else {
        0f
    }

    // 外层 48dp 最小触控热区，内层维持 36dp 视觉玻璃圆球；支持 TV/键盘 D-Pad 焦点描边环
    Box(
        modifier = Modifier
            .size(48.dp)
            .focusable(enabled = !updating, interactionSource = interactionSource)
            .clickable(
                enabled = !updating,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ProfilesHeaderButtonSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clashLiquidGlass(
                    shape = CircleShape,
                    backdrop = backdrop,
                    palette = palette,
                    spec = spec,
                )
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 2.dp,
                            color = colors.primary.copy(alpha = 0.85f),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_baseline_sync),
                contentDescription = stringResource(R.string.update_all),
                tint = iconTint,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer {
                        rotationZ = rotationDegrees
                    },
            )
        }
    }
}
