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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpec
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.AppBackground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val ProfilesHeaderToolbarHeight = 56.dp
private val ProfilesHeaderButtonSize = 36.dp
private val ProfilesEmbeddedBottomClearance = 96.dp

/**
 * 可复用的 Compose “配置文件列表”页面入口（供 `ProfilesDesign` 桥接与 Phase 6 `NavHost` 直接调用）：
 * - 顶部悬浮 36dp 圆形液态玻璃按钮（独立页返回 / 全部更新旋转同步 / 新建）采样
 *   `rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)`，杜绝自采样递归；
 * - 列表项采用零离屏绘制的 [ProfileCardItem] 保障 120Hz 满帧滚动；
 * - 更多菜单直接挂入全局 Layer 3 [LocalLiquidModalHostState]，享受全屏实时背景折射。
 */
@Composable
fun ProfilesScreen(
    state: ProfilesUiState,
    actions: ProfilesScreenActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val modalHostState = LocalLiquidModalHostState.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val background = LocalAppBackground.current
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

    val chromePalette = remember(background, isNight, themePalette) {
        if (background.isCustomVisual) {
            themePalette
        } else {
            LiquidGlassPalette.from(AppBackground.PureMinimal, isNight)
        }
    }
    val headerButtonSpec = remember(isNight) {
        LiquidGlassSpecs.FloatingButton.copy(
            blurRadius = 18.dp,
            refractionHeight = 10.dp,
            refractionAmount = 20.dp,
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
    val isAtTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0
        }
    }
    val scrolledScrimAlpha by animateFloatAsState(
        targetValue = if (!isAtTop) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "profiles_header_scrim_alpha",
    )

    LaunchedEffect(state.scrollToTopToken) {
        if (state.scrollToTopToken > 0 && listState.layoutInfo.totalItemsCount > 0) {
            listState.animateScrollToItem(0)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 1（屏幕局部）：配置卡片列表，录制至 localScrollBackdrop 供上方圆形液态按钮实时折射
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

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = safeStart + 20.dp,
                    end = safeEnd + 20.dp,
                    top = listTopPadding,
                    bottom = listBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        onMenuClick = {
                            showProfileActionSheet(
                                modalHostState = modalHostState,
                                context = context,
                                profile = item,
                                actions = actions,
                            )
                        },
                    )
                }
            }
        }

        // Layer 2（屏幕局部 Chrome）：悬浮顶部栏与 36dp 圆形液态玻璃按钮
        val headerScrimBase = if (isNight) {
            colors.windowBackground.copy(alpha = 0.72f * scrolledScrimAlpha)
        } else {
            colors.windowBackground.copy(alpha = 0.68f * scrolledScrimAlpha)
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to headerScrimBase,
                        0.78f to headerScrimBase.copy(alpha = headerScrimBase.alpha * 0.72f),
                        1f to Color.Transparent,
                    )
                )
                .statusBarsPadding()
                .padding(start = safeStart, end = safeEnd),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ProfilesHeaderToolbarHeight)
                    .padding(
                        start = if (state.embeddedInMain) 20.dp else 16.dp,
                        end = 20.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!state.embeddedInMain) {
                    ProfilesCircleGlassButton(
                        iconRes = R.drawable.ic_baseline_arrow_back,
                        contentDescription = stringResource(R.string.close),
                        iconTint = colors.textPrimary,
                        backdrop = chromeBackdrop,
                        palette = chromePalette,
                        spec = headerButtonSpec,
                        onClick = actions.onBackClick,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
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
                    Spacer(modifier = Modifier.width(10.dp))
                    ProfilesUpdateAllCircleButton(
                        updating = state.allUpdating,
                        iconTint = colors.textPrimary,
                        backdrop = chromeBackdrop,
                        palette = chromePalette,
                        spec = headerButtonSpec,
                        onClick = actions.onUpdateAllClick,
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))
                ProfilesCircleGlassButton(
                    iconRes = R.drawable.ic_baseline_add,
                    contentDescription = stringResource(R.string.create_profile),
                    iconTint = colors.textPrimary,
                    backdrop = chromeBackdrop,
                    palette = chromePalette,
                    spec = headerButtonSpec,
                    onClick = actions.onCreateClick,
                )
            }
        }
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
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "profiles_circle_btn_scale",
    )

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
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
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

@Composable
private fun ProfilesUpdateAllCircleButton(
    updating: Boolean,
    iconTint: Color,
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: LiquidGlassSpec,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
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
            .clip(CircleShape)
            .clickable(
                enabled = !updating,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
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
