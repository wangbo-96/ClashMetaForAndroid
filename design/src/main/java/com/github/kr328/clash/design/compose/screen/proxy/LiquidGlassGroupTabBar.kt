package com.github.kr328.clash.design.compose.screen.proxy

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.glass.ContinuousCapsuleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidDropletContactShadow
import com.github.kr328.clash.design.compose.glass.LiquidDropletIndicator
import com.github.kr328.clash.design.compose.glass.LiquidDropletState
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.buildIosContinuousRoundedRectPath
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.glass.rememberLiquidDropletState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

private val GroupTabBarShape = ContinuousCapsuleShape
private val GroupPickerRowShape = ContinuousRoundedCornerShape(14.dp)

/**
 * 悬浮液态玻璃分段策略组标签栏（支持 RTL 镜像、横向边缘渐变淡出与多策略组快选底部面板）：
 * - 外层胶囊采样 [backdrop]（背景壁纸 + 滚动代理卡片）；
 * - 少量分组自动撑满居中均布，多分组支持横向顺滑滚动、边缘淡出渐变并自动居中当前选中标签；
 * - 跨多页（> 1 页）点击使用 `scrollToPage` 直接落位避免闪过沿途页，同时保留液滴滚滑过渡；
 * - 当策略组数量较多（>= 4）时右侧展示快选按钮，弹出底部列表面板查看全部策略组与当前选中节点。
 */
@Composable
internal fun LiquidGlassGroupTabBar(
    titles: List<String>,
    pagerState: PagerState,
    backdrop: Backdrop,
    onTabReselected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    groupSummaries: List<String?> = emptyList(),
) {
    if (titles.isEmpty()) return

    val context = LocalContext.current
    val modalHostState = LocalLiquidModalHostState.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val themePalette = LocalLiquidPalette.current
    val glassTier = LocalGlassRenderTier.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val fontScale = densityObj.fontScale
    val textMeasurer = rememberTextMeasurer()
    val coroutineScope = rememberCoroutineScope()

    val isGlassOff = glassTier == GlassRenderTier.Off
    val trackPalette = themePalette
    val trackSpec = remember(isNight) {
        LiquidGlassSpecs.ClearLiquidBar.copy(
            refractionHeight = 11.dp,
            refractionAmount = 24.dp,
            shadowRadius = 10.dp,
            shadowAlpha = if (isNight) 0.14f else 0.06f,
        )
    }
    val pickerBtnSpec = remember(isNight) {
        LiquidGlassSpecs.FloatingButton.copy(
            refractionHeight = 10.dp,
            refractionAmount = 20.dp,
            shadowRadius = 10.dp,
            shadowAlpha = if (isNight) 0.14f else 0.06f,
        )
    }

    val activeTextColor = remember(isGlassOff, isNight, colors.onPrimaryContainer, colors.textPrimary) {
        when {
            isGlassOff -> colors.onPrimaryContainer
            isNight -> lerp(Color.White, colors.onPrimaryContainer, 0.28f)
            else -> colors.textPrimary
        }
    }
    val inactiveTextColor = colors.textSecondary.copy(alpha = if (isNight) 0.68f else 0.64f)

    val containerPadPx = with(densityObj) { 4.dp.toPx() }
    val tabPadHPx = with(densityObj) { 12.dp.toPx() }
    val tabMeasureBufferPx = with(densityObj) { 4.dp.toPx() }
    val minTabWidthPx = with(densityObj) { 56.dp.toPx() }
    val maxTabWidthPx = with(densityObj) { 180.dp.toPx() }
    // 提升至 44dp 触控高度，兼顾纤薄液态胶囊视觉、拇指点按精度与大字号防裁切
    val barHeightDp = 44.dp
    val barHeightPx = with(densityObj) { barHeightDp.toPx() }

    // 统一合并 LocalTextStyle 并显式归零 letterSpacing，确保 TextMeasurer 测量宽度与 Material3 Text 实际排版 100% 一致
    val baseTabTextStyle = LocalTextStyle.current.merge(
        TextStyle(
            fontSize = 12.sp,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    )
    val measureStyle = remember(baseTabTextStyle) {
        baseTabTextStyle.copy(fontWeight = FontWeight.Bold)
    }

    val scrollState = rememberScrollState()
    val dropletState = rememberLiquidDropletState(
        restInsetVertical = 3.5.dp,
        maxCornerRadius = 16.dp,
    )
    var animatingFromTabClick by remember { mutableStateOf(false) }
    var tabClickToken by remember { mutableIntStateOf(0) }
    val showQuickSelector = titles.size >= 4

    // 提供一个可从外部（如快选底部面板）调用的跳转回调引用
    var jumpToTabCallback by remember { mutableStateOf<(Int) -> Unit>({}) }

    fun openGroupPickerSheet() {
        val currentIdx = pagerState.currentPage.coerceIn(0, titles.lastIndex)
        modalHostState.showBottomSheet(
            title = context.getString(R.string.proxy_all_groups),
            subtitle = context.getString(R.string.proxy_groups_count, titles.size),
        ) { dismiss ->
            val accentColor = if (isNight) colors.onPrimaryContainer else colors.primary
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                for (index in titles.indices) {
                    val isSelected = index == currentIdx
                    val summary = groupSummaries.getOrNull(index)?.takeIf { it.isNotBlank() }
                    val rowInteraction = remember(index) { MutableInteractionSource() }
                    val rowPressed by rowInteraction.collectIsPressedAsState()
                    val rowFocused by rowInteraction.collectIsFocusedAsState()
                    val rowBg = when {
                        isSelected -> accentColor.copy(alpha = if (isNight) 0.16f else 0.10f)
                        rowPressed -> accentColor.copy(alpha = if (isNight) 0.14f else 0.08f)
                        rowFocused -> accentColor.copy(alpha = if (isNight) 0.12f else 0.06f)
                        else -> Color.Transparent
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(GroupPickerRowShape)
                            .background(rowBg)
                            .then(
                                if (rowFocused) {
                                    Modifier.border(
                                        width = 1.5.dp,
                                        color = colors.primary.copy(alpha = 0.8f),
                                        shape = GroupPickerRowShape,
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                role = Role.Tab,
                                interactionSource = rowInteraction,
                                indication = null,
                            ) {
                                dismiss()
                                jumpToTabCallback(index)
                            }
                            .semantics { selected = isSelected }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = titles[index],
                                color = if (isSelected) accentColor else colors.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (summary != null) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = summary,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        if (isSelected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ios_checkmark),
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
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

            val naturalWidthsPx = remember(titles, density, fontScale, measureStyle) {
                FloatArray(titles.size) { idx ->
                    val measuredW = textMeasurer.measure(
                        text = titles[idx],
                        style = measureStyle,
                        maxLines = 1,
                        softWrap = false,
                    ).size.width.toFloat()
                    ceil(measuredW + tabPadHPx * 2f + tabMeasureBufferPx).coerceIn(minTabWidthPx, maxTabWidthPx)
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

            // 逻辑起始坐标（LTR 下为左起，RTL 下为右起，直接对应 horizontalScroll 偏移计算）
            val logicalLeftsPx = remember(finalWidthsPx) {
                FloatArray(finalWidthsPx.size).apply {
                    var cursor = containerPadPx
                    for (i in finalWidthsPx.indices) {
                        this[i] = cursor
                        cursor += finalWidthsPx[i]
                    }
                }
            }
            val logicalRightsPx = remember(finalWidthsPx, logicalLeftsPx) {
                FloatArray(finalWidthsPx.size) { i -> logicalLeftsPx[i] + finalWidthsPx[i] }
            }
            val totalTrackWidthPx = remember(finalWidthsPx, barWidthPx) {
                (finalWidthsPx.sum() + containerPadPx * 2f).coerceAtLeast(barWidthPx)
            }
            val totalTrackWidthDp = with(densityObj) { totalTrackWidthPx.toDp() }

            // 物理 Canvas / 透镜坐标：RTL 模式下按总轨道宽度执行水平镜像，确保液滴与文字槽位严格重合
            val visualLeftsPx = remember(logicalLeftsPx, logicalRightsPx, totalTrackWidthPx, isRtl) {
                if (!isRtl) {
                    logicalLeftsPx
                } else {
                    FloatArray(logicalLeftsPx.size) { i -> totalTrackWidthPx - logicalRightsPx[i] }
                }
            }
            val visualRightsPx = remember(logicalLeftsPx, logicalRightsPx, totalTrackWidthPx, isRtl) {
                if (!isRtl) {
                    logicalRightsPx
                } else {
                    FloatArray(logicalRightsPx.size) { i -> totalTrackWidthPx - logicalLeftsPx[i] }
                }
            }

            fun targetScrollForLogicalCenter(centerX: Float): Int {
                val maxScroll = (totalTrackWidthPx - barWidthPx).coerceAtLeast(0f)
                if (maxScroll <= 0f) return 0
                return (centerX - barWidthPx * 0.5f).roundToInt().coerceIn(0, maxScroll.roundToInt())
            }

            // 初次布局、方向切换或策略组/宽度变化时立即落位液滴与滚动居中位置
            LaunchedEffect(titles, barWidthPx, isRtl) {
                val idx = pagerState.currentPage.coerceIn(0, titles.lastIndex)
                dropletState.snapTo(visualLeftsPx[idx], visualRightsPx[idx])
                val logicalCenter = (logicalLeftsPx[idx] + logicalRightsPx[idx]) * 0.5f
                scrollState.scrollTo(targetScrollForLogicalCenter(logicalCenter))
            }

            // 1:1 追踪 HorizontalPager 手势横划，实时插值物理液滴区间与逻辑居中滚动
            LaunchedEffect(pagerState, visualLeftsPx, visualRightsPx, logicalLeftsPx, logicalRightsPx, barWidthPx, isRtl) {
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
                    if (leftIdx !in visualLeftsPx.indices || rightIdx !in visualRightsPx.indices) return@collect
                    val frac = (pageFloat - leftIdx).coerceIn(0f, 1f)

                    val vLeft = visualLeftsPx[leftIdx] + (visualLeftsPx[rightIdx] - visualLeftsPx[leftIdx]) * frac
                    val vRight = visualRightsPx[leftIdx] + (visualRightsPx[rightIdx] - visualRightsPx[leftIdx]) * frac
                    if (scrolling || !dropletState.isAnimating) {
                        dropletState.snapTo(vLeft, vRight)
                    }

                    val lLeft = logicalLeftsPx[leftIdx] + (logicalLeftsPx[rightIdx] - logicalLeftsPx[leftIdx]) * frac
                    val lRight = logicalRightsPx[leftIdx] + (logicalRightsPx[rightIdx] - logicalRightsPx[leftIdx]) * frac
                    val targetScroll = targetScrollForLogicalCenter((lLeft + lRight) * 0.5f)
                    if (scrolling) {
                        scrollState.scrollTo(targetScroll)
                    } else {
                        scrollState.animateScrollTo(targetScroll)
                    }
                }
            }

            fun handleTabClick(index: Int) {
                if (index !in titles.indices) return
                val vLeft = visualLeftsPx[index]
                val vRight = visualRightsPx[index]
                val centerScroll = targetScrollForLogicalCenter((logicalLeftsPx[index] + logicalRightsPx[index]) * 0.5f)

                if (index == pagerState.currentPage) {
                    coroutineScope.launch { scrollState.animateScrollTo(centerScroll) }
                    onTabReselected(index)
                    return
                }

                val myToken = ++tabClickToken
                animatingFromTabClick = true
                dropletState.animateTo(vLeft, vRight)
                coroutineScope.launch {
                    launch { scrollState.animateScrollTo(centerScroll) }
                    try {
                        // 跨多页（> 1 页）跳转直接 scrollToPage，避免闪过沿途多个策略组页面
                        if (abs(index - pagerState.currentPage) > 1) {
                            pagerState.scrollToPage(index)
                        } else {
                            pagerState.animateScrollToPage(index)
                        }
                    } finally {
                        if (myToken == tabClickToken) {
                            animatingFromTabClick = false
                            val settled = pagerState.currentPage.coerceIn(0, titles.lastIndex)
                            if (settled != index) {
                                dropletState.snapTo(visualLeftsPx[settled], visualRightsPx[settled])
                            }
                        }
                    }
                }
            }

            jumpToTabCallback = ::handleTabClick

            val showStartFade by remember {
                derivedStateOf { scrollState.maxValue > 0 && scrollState.value > 2 }
            }
            val showEndFade by remember {
                derivedStateOf { scrollState.maxValue > 0 && scrollState.value < scrollState.maxValue - 2 }
            }
            val showLeftFade = if (isRtl) showEndFade else showStartFade
            val showRightFade = if (isRtl) showStartFade else showEndFade

            val useDropletLens = !isGlassOff && glassTier.usesLensRefraction
            val itemsOnlyBackdrop = if (useDropletLens) rememberLayerBackdrop() else null
            val dropletLensBackdrop: Backdrop = when {
                itemsOnlyBackdrop != null && backdrop !== emptyBackdrop() ->
                    rememberCombinedBackdrop(backdrop, itemsOnlyBackdrop)
                itemsOnlyBackdrop != null -> itemsOnlyBackdrop
                else -> emptyBackdrop()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // 多分组可横向滚动时在溢出边缘叠加透明渐变淡出，明确暗示左右可继续滑动
                    .then(
                        if (showLeftFade || showRightFade) {
                            Modifier
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent {
                                    drawContent()
                                    val fadePx = 22.dp.toPx().coerceAtMost(size.width * 0.18f)
                                    if (showLeftFade && fadePx > 1f) {
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                colors = listOf(Color.Transparent, Color.Black),
                                                startX = 0f,
                                                endX = fadePx,
                                            ),
                                            topLeft = Offset.Zero,
                                            size = Size(fadePx, size.height),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                                    if (showRightFade && fadePx > 1f) {
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                colors = listOf(Color.Black, Color.Transparent),
                                                startX = size.width - fadePx,
                                                endX = size.width,
                                            ),
                                            topLeft = Offset(size.width - fadePx, 0f),
                                            size = Size(fadePx, size.height),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                                }
                        } else {
                            Modifier
                        }
                    )
                    .horizontalScroll(scrollState),
            ) {
                Box(
                    modifier = Modifier
                        .width(totalTrackWidthDp)
                        .fillMaxHeight(),
                ) {
                    // 按渲染档位绘制指示器：Off 档使用纯色平涂胶囊，Lightweight 档绘制底层液滴，FullRefraction 档先画底影
                    when {
                        isGlassOff -> {
                            FlatGroupTabIndicator(state = dropletState)
                        }
                        !useDropletLens -> {
                            LiquidDropletIndicator(
                                state = dropletState,
                                emphasized = false,
                                overlayOnLens = false,
                            )
                        }
                        else -> {
                            LiquidDropletContactShadow(state = dropletState)
                        }
                    }

                    // 分组文案层：开启透镜时单独录制进纯透明底 itemsOnlyBackdrop，保持 100% 透亮玻璃折射
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (itemsOnlyBackdrop != null) {
                                    Modifier.layerBackdrop(itemsOnlyBackdrop)
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (index in titles.indices) {
                            val tabWidthDp = with(densityObj) { finalWidthsPx[index].toDp() }
                            val proximity = if (dropletState.initialized) {
                                dropletState.proximityForSlot(visualLeftsPx[index], visualRightsPx[index])
                            } else if (index == pagerState.currentPage) {
                                1f
                            } else {
                                0f
                            }
                            val textColor = lerp(inactiveTextColor, activeTextColor, proximity)
                            val textScale = if (isGlassOff) {
                                1f
                            } else {
                                1f + proximity * (0.02f + 0.04f * dropletState.beadFactor)
                            }
                            val isSelected = index == pagerState.currentPage
                            val interactionSource = remember(index) { MutableInteractionSource() }
                            val focused by interactionSource.collectIsFocusedAsState()

                            Box(
                                modifier = Modifier
                                    .width(tabWidthDp)
                                    .fillMaxHeight()
                                    .then(
                                        if (focused) {
                                            Modifier
                                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = colors.primary.copy(alpha = 0.80f),
                                                    shape = ContinuousCapsuleShape,
                                                )
                                        } else {
                                            Modifier
                                        }
                                    )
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
                                    style = baseTabTextStyle.copy(
                                        fontWeight = if (proximity >= 0.5f) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = textScale
                                        scaleY = textScale
                                    },
                                )
                            }
                        }
                    }

                    // Android 13+ 顶层液滴透镜 + 极清澈水滴细边：同时对分组文字与底层节点列表产生折射与彩虹色散
                    if (useDropletLens && dropletState.initialized && dropletState.currentWidth > 2f) {
                        GroupTabDropletBackdropLens(
                            state = dropletState,
                            trackWidthPx = totalTrackWidthPx,
                            trackHeightPx = barHeightPx,
                            backdrop = dropletLensBackdrop,
                        )
                        LiquidDropletIndicator(
                            state = dropletState,
                            emphasized = false,
                            overlayOnLens = true,
                        )
                    }
                }
            }
        }

        if (showQuickSelector) {
            Spacer(modifier = Modifier.width(8.dp))
            GroupQuickSelectorButton(
                backdrop = backdrop,
                palette = trackPalette,
                spec = pickerBtnSpec,
                onClick = ::openGroupPickerSheet,
            )
        }
    }
}

/**
 * 策略组栏右侧快选圆形液态玻璃按钮（44dp 视觉胶囊 + 48dp 触控高度 + D-Pad 焦点环）。
 */
@Composable
private fun GroupQuickSelectorButton(
    backdrop: Backdrop,
    palette: LiquidGlassPalette,
    spec: com.github.kr328.clash.design.compose.glass.LiquidGlassSpec,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "proxy_group_picker_btn_scale",
    )

    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 44.dp)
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
            .then(
                if (focused) {
                    Modifier.border(
                        width = 2.dp,
                        color = colors.primary.copy(alpha = 0.80f),
                        shape = CircleShape,
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.proxy_all_groups),
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * 玻璃关闭档位（`GlassRenderTier.Off`）专用纯色平涂选中胶囊：
 * 复用 [LiquidDropletState] 同步横划与点击切换过渡，但去除镜面渐变、顶部高光与接触影，保持清爽高对比实体观感。
 */
@Composable
private fun FlatGroupTabIndicator(
    state: LiquidDropletState,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val density = LocalDensity.current.density

    LaunchedEffect(state, state.animationToken) {
        while (state.isAnimating) {
            val keepGoing = withFrameNanos { frameNanos ->
                state.stepFrame(frameNanos)
            }
            if (!keepGoing) break
        }
    }

    val pillPath = remember { Path() }
    val fillColor = colors.primaryContainer

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size -> state.trackHeightPx = size.height.toFloat() },
    ) {
        if (!state.initialized || size.height <= 0f || state.currentWidth <= 1f) return@Canvas

        val w = size.width
        val h = size.height
        // 复用 computeCurrentHeightPx：静止态保持原胶囊高度，滑切聚珠态同步收缩为居中正圆，避免 Off 档变成瘦长竖椭圆
        val currentHeight = state.computeCurrentHeightPx(h)
        val halfWidth = state.currentWidth * 0.5f

        val left = (state.currentCenterX - halfWidth).coerceAtLeast(density * 2.5f)
        val right = (state.currentCenterX + halfWidth).coerceAtMost(w - density * 2.5f)
        val top = (h - currentHeight) * 0.5f
        val bottom = top + currentHeight

        val pillWidth = (right - left).coerceAtLeast(2f)
        val pillHeight = (bottom - top).coerceAtLeast(2f)
        val cornerRadius = min(min(pillWidth, pillHeight) * 0.5f, density * state.maxCornerRadiusDp)

        buildIosContinuousRoundedRectPath(
            outPath = pillPath,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            topLeftRadius = cornerRadius,
        )
        drawPath(
            path = pillPath,
            color = fillColor,
        )
    }
}

@Composable
private fun GroupTabDropletBackdropLens(
    state: LiquidDropletState,
    trackWidthPx: Float,
    trackHeightPx: Float,
    backdrop: Backdrop,
) {
    if (backdrop === emptyBackdrop() || trackHeightPx <= 0f) return
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val bead = state.beadFactor

    val currentHeight = state.computeCurrentHeightPx(trackHeightPx)
    val halfWidth = state.currentWidth * 0.5f

    val left = (state.currentCenterX - halfWidth).coerceAtLeast(density * 2.5f)
    val right = (state.currentCenterX + halfWidth).coerceAtMost(trackWidthPx - density * 2.5f)
    val top = (trackHeightPx - currentHeight) * 0.5f
    val bottom = top + currentHeight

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
            // 使用绝对坐标偏移，避免 RTL 下对已镜像的物理 X 坐标二次镜像
            .absoluteOffset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .size(width = widthDp, height = heightDp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { ContinuousRoundedCornerShape(cornerDp) },
                effects = {
                    // 按当前液滴最短边等比约束折射边宽与折射量，避免约 21dp 小圆珠触发超过半径的光学畸变
                    val minSide = min(size.width, size.height).coerceAtLeast(2f)
                    val restRefractionH = min(7.5f * density, minSide * 0.27f)
                    val beadRefractionH = min(7.5f * density, minSide * 0.38f)
                    val refractionH = (restRefractionH + (beadRefractionH - restRefractionH) * bead)
                        .coerceAtMost(minSide * 0.42f)
                    val restAmount = 14f * density
                    val beadAmount = min(18f * density, minSide * 0.75f)
                    val refractionAmt = restAmount + (beadAmount - restAmount) * bead
                    lens(
                        refractionHeight = refractionH,
                        refractionAmount = refractionAmt,
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                },
                highlight = null,
                shadow = null,
            )
    )
}
