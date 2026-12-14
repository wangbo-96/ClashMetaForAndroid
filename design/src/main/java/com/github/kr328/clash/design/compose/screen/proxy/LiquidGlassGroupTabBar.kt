package com.github.kr328.clash.design.compose.screen.proxy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.compose.glass.LiquidDropletIndicator
import com.github.kr328.clash.design.compose.glass.LiquidDropletState
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.glass.rememberLiquidDropletState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.model.AppBackground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

private val GroupTabBarShape = RoundedCornerShape(50)

/**
 * 悬浮液态玻璃分段策略组标签栏（1:1 移植 `LiquidGlassTabBar.kt` 并升级为 iOS 26 光学折射）：
 * - 外层胶囊采样 [backdrop]（背景壁纸 + 滚动代理卡片）；
 * - 少量分组自动撑满居中均布，多分组支持横向顺滑滚动并自动居中当前选中标签；
 * - 与 `HorizontalPager` 1:1 跟手同步，点击跨页触发三段三次贝塞尔液滴滚滑，重复点击当前分组触发滚回顶部；
 * - 在 Android 13+（`FullRefraction`）下叠加内层嵌套透镜层，滑过标签文案时呈现真实液滴折射。
 */
@Composable
internal fun LiquidGlassGroupTabBar(
    titles: List<String>,
    pagerState: PagerState,
    backdrop: Backdrop,
    onTabReselected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (titles.isEmpty()) return

    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val background = LocalAppBackground.current
    val themePalette = LocalLiquidPalette.current
    val glassTier = LocalGlassRenderTier.current
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val fontScale = densityObj.fontScale
    val textMeasurer = rememberTextMeasurer()
    val coroutineScope = rememberCoroutineScope()

    val trackPalette = remember(background, isNight, themePalette) {
        if (background.isCustomVisual) {
            themePalette
        } else {
            LiquidGlassPalette.from(AppBackground.PureMinimal, isNight)
        }
    }
    val trackSpec = remember(isNight) {
        LiquidGlassSpecs.ChromeBar.copy(
            blurRadius = 22.dp,
            refractionHeight = 10.dp,
            refractionAmount = 22.dp,
            chromaticAberration = false,
            shadowRadius = 10.dp,
            shadowAlpha = if (isNight) 0.14f else 0.06f,
        )
    }

    val activeTextColor = remember(isNight, colors.primary, colors.onPrimaryContainer) {
        if (isNight) {
            lerp(Color.White, colors.onPrimaryContainer, 0.28f)
        } else {
            colors.primary
        }
    }
    val inactiveTextColor = colors.textSecondary

    val containerPadPx = with(densityObj) { 4.dp.toPx() }
    val tabPadHPx = with(densityObj) { 12.dp.toPx() }
    val minTabWidthPx = with(densityObj) { 56.dp.toPx() }
    val maxTabWidthPx = with(densityObj) { 180.dp.toPx() }
    val barHeightDp = 38.dp
    val barHeightPx = with(densityObj) { barHeightDp.toPx() }

    val measureStyle = remember {
        TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }

    val scrollState = rememberScrollState()
    val dropletState = rememberLiquidDropletState(
        restInsetVertical = 3.5.dp,
        maxCornerRadius = 16.dp,
    )
    var animatingFromTabClick by remember { mutableStateOf(false) }
    var tabClickToken by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeightDp)
            .clashLiquidGlass(
                shape = GroupTabBarShape,
                backdrop = backdrop,
                palette = trackPalette,
                spec = trackSpec,
            )
            .clip(GroupTabBarShape),
    ) {
        val barWidthPx = with(densityObj) { maxWidth.toPx() }.coerceAtLeast(1f)

        val naturalWidthsPx = remember(titles, density, fontScale) {
            FloatArray(titles.size) { idx ->
                val measuredW = textMeasurer.measure(
                    text = titles[idx],
                    style = measureStyle,
                    maxLines = 1,
                ).size.width.toFloat()
                ceil(measuredW + tabPadHPx * 2f).coerceIn(minTabWidthPx, maxTabWidthPx)
            }
        }

        val finalWidthsPx = remember(naturalWidthsPx, barWidthPx) {
            val totalNatural = naturalWidthsPx.sum()
            val availableW = (barWidthPx - containerPadPx * 2f).coerceAtLeast(0f)
            if (availableW > 0f && totalNatural <= availableW && naturalWidthsPx.isNotEmpty()) {
                val extraPerTab = (availableW - totalNatural) / naturalWidthsPx.size.toFloat()
                FloatArray(naturalWidthsPx.size) { idx -> naturalWidthsPx[idx] + extraPerTab }
            } else {
                naturalWidthsPx
            }
        }

        val slotLeftsPx = remember(finalWidthsPx) {
            FloatArray(finalWidthsPx.size).apply {
                var cursor = containerPadPx
                for (i in finalWidthsPx.indices) {
                    this[i] = cursor
                    cursor += finalWidthsPx[i]
                }
            }
        }
        val slotRightsPx = remember(finalWidthsPx, slotLeftsPx) {
            FloatArray(finalWidthsPx.size) { i -> slotLeftsPx[i] + finalWidthsPx[i] }
        }
        val totalTrackWidthPx = remember(finalWidthsPx) {
            (finalWidthsPx.sum() + containerPadPx * 2f).coerceAtLeast(barWidthPx)
        }
        val totalTrackWidthDp = with(densityObj) { totalTrackWidthPx.toDp() }

        fun targetScrollForCenter(centerX: Float): Int {
            val maxScroll = (totalTrackWidthPx - barWidthPx).coerceAtLeast(0f)
            if (maxScroll <= 0f) return 0
            return (centerX - barWidthPx * 0.5f).roundToInt().coerceIn(0, maxScroll.roundToInt())
        }

        // 初次布局或策略组/宽度变化时立即落位液滴与滚动居中位置
        LaunchedEffect(titles, barWidthPx) {
            val idx = pagerState.currentPage.coerceIn(0, titles.lastIndex)
            val left = slotLeftsPx[idx]
            val right = slotRightsPx[idx]
            dropletState.snapTo(left, right)
            scrollState.scrollTo(targetScrollForCenter((left + right) * 0.5f))
        }

        // 1:1 追踪 HorizontalPager 手势横划，实时插值液滴区间与居中滚动
        LaunchedEffect(pagerState, slotLeftsPx, slotRightsPx, barWidthPx) {
            snapshotFlow {
                Triple(
                    pagerState.currentPage,
                    pagerState.currentPageOffsetFraction,
                    pagerState.isScrollInProgress,
                )
            }.collect { (page, offsetFraction, scrolling) ->
                if (titles.isEmpty()) return@collect
                if (animatingFromTabClick) return@collect

                val maxIdx = titles.lastIndex
                val pageFloat = (page + offsetFraction).coerceIn(0f, maxIdx.toFloat())
                val leftIdx = floor(pageFloat).toInt().coerceIn(0, maxIdx)
                val rightIdx = (leftIdx + 1).coerceIn(0, maxIdx)
                if (leftIdx !in slotLeftsPx.indices || rightIdx !in slotRightsPx.indices) return@collect
                val frac = (pageFloat - leftIdx).coerceIn(0f, 1f)

                val left = slotLeftsPx[leftIdx] + (slotLeftsPx[rightIdx] - slotLeftsPx[leftIdx]) * frac
                val right = slotRightsPx[leftIdx] + (slotRightsPx[rightIdx] - slotRightsPx[leftIdx]) * frac
                if (scrolling || !dropletState.isAnimating) {
                    dropletState.snapTo(left, right)
                }

                val centerX = (left + right) * 0.5f
                val targetScroll = targetScrollForCenter(centerX)
                if (scrolling) {
                    scrollState.scrollTo(targetScroll)
                } else {
                    scrollState.animateScrollTo(targetScroll)
                }
            }
        }

        fun handleTabClick(index: Int) {
            if (index !in titles.indices) return
            val left = slotLeftsPx[index]
            val right = slotRightsPx[index]
            val centerScroll = targetScrollForCenter((left + right) * 0.5f)

            if (index == pagerState.currentPage) {
                coroutineScope.launch { scrollState.animateScrollTo(centerScroll) }
                onTabReselected(index)
                return
            }

            val myToken = ++tabClickToken
            animatingFromTabClick = true
            dropletState.animateTo(left, right)
            coroutineScope.launch {
                launch { scrollState.animateScrollTo(centerScroll) }
                try {
                    pagerState.animateScrollToPage(index)
                } finally {
                    if (myToken == tabClickToken) {
                        animatingFromTabClick = false
                        val settled = pagerState.currentPage.coerceIn(0, titles.lastIndex)
                        if (settled != index) {
                            dropletState.snapTo(slotLeftsPx[settled], slotRightsPx[settled])
                        }
                    }
                }
            }
        }

        val useNestedLens = glassTier.usesLensRefraction
        val nestedItemsBackdrop = if (useNestedLens) rememberLayerBackdrop() else null

        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState),
        ) {
            Box(
                modifier = Modifier
                    .width(totalTrackWidthDp)
                    .fillMaxHeight(),
            ) {
                // 内层：液滴主体 + 分组标签文案，录制至嵌套 Backdrop 供上方光学透镜实时折射
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (nestedItemsBackdrop != null) {
                                Modifier.layerBackdrop(nestedItemsBackdrop)
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    LiquidDropletIndicator(
                        state = dropletState,
                        emphasized = false,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (index in titles.indices) {
                            val tabWidthDp = with(densityObj) { finalWidthsPx[index].toDp() }
                            val proximity = if (dropletState.initialized) {
                                dropletState.proximityForSlot(slotLeftsPx[index], slotRightsPx[index])
                            } else if (index == pagerState.currentPage) {
                                1f
                            } else {
                                0f
                            }
                            val textColor = lerp(inactiveTextColor, activeTextColor, proximity)
                            val textScale = 1f + proximity * (0.02f + 0.04f * dropletState.beadFactor)
                            val isSelected = index == pagerState.currentPage
                            val interactionSource = remember(index) { MutableInteractionSource() }

                            Box(
                                modifier = Modifier
                                    .width(tabWidthDp)
                                    .fillMaxHeight()
                                    .clickable(
                                        role = Role.Tab,
                                        interactionSource = interactionSource,
                                        indication = null,
                                        onClick = { handleTabClick(index) },
                                    )
                                    .semantics {
                                        selected = isSelected
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = titles[index],
                                    color = textColor,
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        fontWeight = if (proximity >= 0.5f) FontWeight.Bold else FontWeight.Medium,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = textScale
                                        scaleY = textScale
                                    },
                                )
                            }
                        }
                    }
                }

                // Android 13+ 顶层液滴透镜折光覆盖层（完全对齐内部滚动轨道坐标）
                if (nestedItemsBackdrop != null && dropletState.initialized && dropletState.currentWidth > 2f) {
                    GroupTabDropletLensOverlay(
                        state = dropletState,
                        trackWidthPx = totalTrackWidthPx,
                        trackHeightPx = barHeightPx,
                        itemsBackdrop = nestedItemsBackdrop,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupTabDropletLensOverlay(
    state: LiquidDropletState,
    trackWidthPx: Float,
    trackHeightPx: Float,
    itemsBackdrop: Backdrop,
) {
    if (itemsBackdrop === emptyBackdrop() || trackHeightPx <= 0f) return
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val bead = state.beadFactor

    val restInsetVertical = density * state.restInsetVerticalDp
    val extraVertical = density * 2.2f * bead
    val halfWidth = state.currentWidth * 0.5f

    val left = (state.currentCenterX - halfWidth).coerceAtLeast(density * 2.5f)
    val right = (state.currentCenterX + halfWidth).coerceAtMost(trackWidthPx - density * 2.5f)
    val top = (restInsetVertical - extraVertical).coerceAtLeast(density * 1.8f)
    val bottom = (trackHeightPx - restInsetVertical + extraVertical).coerceAtMost(trackHeightPx - density * 1.8f)

    val pillW = (right - left).coerceAtLeast(2f)
    val pillH = (bottom - top).coerceAtLeast(2f)
    val restRadius = min(pillH * 0.5f, density * state.maxCornerRadiusDp)
    val beadRadius = min(pillW, pillH) * 0.5f
    val cornerRadiusPx = restRadius + (beadRadius - restRadius) * bead

    val widthDp = with(densityObj) { pillW.toDp() }
    val heightDp = with(densityObj) { pillH.toDp() }
    val cornerDp = with(densityObj) { cornerRadiusPx.toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .size(width = widthDp, height = heightDp)
            .drawBackdrop(
                backdrop = itemsBackdrop,
                shape = { RoundedCornerShape(cornerDp) },
                effects = {
                    val dynamicBlur = (0.3f + 1.2f * bead) * density
                    if (dynamicBlur > 0.5f) {
                        blur(radius = dynamicBlur)
                    }
                    lens(
                        refractionHeight = (6.5f + 4.5f * bead) * density,
                        refractionAmount = (12f + 12f * bead) * density,
                        depthEffect = true,
                        chromaticAberration = bead > 0.12f,
                    )
                },
                highlight = null,
                shadow = null,
            )
    )
}
