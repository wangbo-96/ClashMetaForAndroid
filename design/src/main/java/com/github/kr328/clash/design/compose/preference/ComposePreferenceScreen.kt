package com.github.kr328.clash.design.compose.preference

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.DrawableCompat
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassDivider
import com.github.kr328.clash.design.compose.components.LiquidGlassSwitch
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Compose 响应式设置条目节点体系（所有可变字段由 `mutableStateOf` 驱动，修改即实时重组）。
 */
@Stable
sealed interface PreferenceNode {
    val id: Long
    var enabled: Boolean
}

@Stable
class CategoryNode(
    override val id: Long,
    initialTitle: String,
) : PreferenceNode {
    var title: String by mutableStateOf(initialTitle)
    override var enabled: Boolean by mutableStateOf(true)
}

@Stable
class TipsNode(
    override val id: Long,
    initialText: CharSequence? = null,
) : PreferenceNode {
    var text: CharSequence? by mutableStateOf(initialText)
    override var enabled: Boolean by mutableStateOf(true)
}

@Stable
class ClickableNode(
    override val id: Long,
    initialTitle: CharSequence = "",
    @DrawableRes initialIconRes: Int? = null,
    initialSummary: CharSequence? = null,
) : PreferenceNode {
    var title: CharSequence by mutableStateOf(initialTitle)
    var iconRes: Int? by mutableStateOf(initialIconRes)
    var iconDrawable: Drawable? by mutableStateOf(null)
    var summary: CharSequence? by mutableStateOf(initialSummary)
    var onClick: (() -> Unit)? by mutableStateOf(null)
    override var enabled: Boolean by mutableStateOf(true)
}

@Stable
class SwitchNode(
    override val id: Long,
    initialTitle: CharSequence? = null,
    @DrawableRes initialIconRes: Int? = null,
    initialSummary: CharSequence? = null,
    initialChecked: Boolean = false,
    initialInitialized: Boolean = true,
) : PreferenceNode {
    var title: CharSequence? by mutableStateOf(initialTitle)
    var iconRes: Int? by mutableStateOf(initialIconRes)
    var iconDrawable: Drawable? by mutableStateOf(null)
    var summary: CharSequence? by mutableStateOf(initialSummary)
    var checked: Boolean by mutableStateOf(initialChecked)
    // 标记异步存储中的初始开关值是否已就绪，避免首次回填把关闭态动画成开启态
    var initialized: Boolean by mutableStateOf(initialInitialized)
    var onToggle: (() -> Unit)? by mutableStateOf(null)
    override var enabled: Boolean by mutableStateOf(true)
}

/**
 * Compose 设置页状态容器：按顺序收集 `preferenceScreen { ... }` 注册的全部节点，
 * 供 [LiquidPreferenceScreen] 自动归类为液态玻璃分组卡片与独立提示条。
 */
@Stable
class ComposePreferenceScreenState(
    val scope: CoroutineScope,
    val context: Context,
) {
    private val idGenerator = AtomicLong(1L)
    val nodes = mutableStateListOf<PreferenceNode>()

    fun nextId(): Long = idGenerator.getAndIncrement()

    fun addNode(node: PreferenceNode) {
        nodes.add(node)
    }
}

private sealed interface PreferenceSection {
    val key: String

    data class TipsBanner(val node: TipsNode) : PreferenceSection {
        override val key: String = "tips_${node.id}"
    }

    data class GroupedCard(
        val header: CategoryNode?,
        val rows: List<PreferenceNode>,
    ) : PreferenceSection {
        override val key: String = header?.let { "cat_${it.id}" }
            ?: "lead_${rows.firstOrNull()?.id ?: 0L}"
    }
}

private fun groupPreferenceNodes(nodes: List<PreferenceNode>): List<PreferenceSection> {
    val sections = ArrayList<PreferenceSection>()
    var pendingCategory: CategoryNode? = null
    var currentRows = ArrayList<PreferenceNode>()

    fun flushCard() {
        if (currentRows.isNotEmpty()) {
            sections.add(PreferenceSection.GroupedCard(pendingCategory, currentRows))
            currentRows = ArrayList()
            pendingCategory = null
        }
    }

    for (node in nodes) {
        when (node) {
            is TipsNode -> {
                if (!node.text.isNullOrBlank()) {
                    flushCard()
                    sections.add(PreferenceSection.TipsBanner(node))
                }
            }
            is CategoryNode -> {
                flushCard()
                pendingCategory = node
            }
            is ClickableNode, is SwitchNode -> {
                currentRows.add(node)
            }
        }
    }
    flushCard()
    return sections
}

/**
 * 将 Android `Spanned`（如 `HtmlCompat.fromHtml` 产出的 `<strong>`/`<em>`/`<u>`）无损转换为 Compose [AnnotatedString]。
 */
fun CharSequence.toComposeAnnotatedString(): AnnotatedString {
    if (this !is Spanned) {
        return AnnotatedString(this.toString())
    }
    return buildAnnotatedString {
        append(this@toComposeAnnotatedString.toString())
        val spans = getSpans(0, length, Any::class.java)
        for (span in spans) {
            val start = getSpanStart(span).coerceIn(0, length)
            val end = getSpanEnd(span).coerceIn(start, length)
            if (start >= end) continue
            when (span) {
                is StyleSpan -> when (span.style) {
                    Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                    Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                    Typeface.BOLD_ITALIC -> addStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                        start,
                        end,
                    )
                }
                is UnderlineSpan -> {
                    addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
                }
                is ForegroundColorSpan -> {
                    addStyle(SpanStyle(color = Color(span.foregroundColor)), start, end)
                }
            }
        }
    }
}

private val PreferenceMaxContentWidth = 680.dp

/**
 * 通用 iOS 26 液态玻璃设置页容器：
 * - 顶部悬浮 [LiquidTopBar] 实时采样下方滚动列表（[LocalContentBackdrop]）；
 * - 主体列表自动按 `category(...)` 切分为分组卡片，连续条目之间绘制 0.75dp 柔和内缩分割线；
 * - 默认使用 [LightweightGlassCard]（`useLightweightCards = true`）保障长列表（如 Override / MetaFeature）
 *   在 120Hz 屏幕上零掉帧；极短单卡页可按需开启 `useLightweightCards = false`。
 */
@Composable
fun LiquidPreferenceScreen(
    title: String,
    state: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    topBarActions: @Composable RowScope.() -> Unit = {},
    useLightweightCards: Boolean = true,
) {
    val sections by remember(state) {
        derivedStateOf { groupPreferenceNodes(state.nodes) }
    }

    val layoutDirection = LocalLayoutDirection.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val horizontalSafePadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val startSafeInset = horizontalSafePadding.calculateStartPadding(layoutDirection)
    val endSafeInset = horizontalSafePadding.calculateEndPadding(layoutDirection)
    val topBarClearance = statusBarTop + 74.dp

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
                start = startSafeInset + 16.dp,
                end = endSafeInset + 16.dp,
                top = topBarClearance + 8.dp,
                bottom = navBarBottom + 28.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = sections,
                key = { it.key },
            ) { section ->
                val itemModifier = Modifier
                    .widthIn(max = PreferenceMaxContentWidth)
                    .fillMaxWidth()
                when (section) {
                    is PreferenceSection.TipsBanner -> {
                        PreferenceTipsBanner(
                            node = section.node,
                            useLightweightCards = useLightweightCards,
                            modifier = itemModifier,
                        )
                    }
                    is PreferenceSection.GroupedCard -> {
                        PreferenceGroupCard(
                            header = section.header,
                            rows = section.rows,
                            useLightweightCards = useLightweightCards,
                            modifier = itemModifier,
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = title,
                subtitle = subtitle,
                onBackClick = onBackClick,
                actions = topBarActions,
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

@Composable
private fun PreferenceTipsBanner(
    node: TipsNode,
    useLightweightCards: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val text = node.text ?: return
    val annotated = remember(text) { text.toComposeAnnotatedString() }

    val bannerModifier = modifier
        .graphicsLayer { alpha = if (node.enabled) 1f else 0.33f }

    val bannerContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = annotated,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                ),
            )
        }
    }

    if (useLightweightCards) {
        LightweightGlassCard(
            shape = ContinuousRoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = bannerModifier,
        ) {
            bannerContent()
        }
    } else {
        LiquidGlassCard(
            shape = ContinuousRoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = bannerModifier,
        ) {
            bannerContent()
        }
    }
}

@Composable
private fun PreferenceGroupCard(
    header: CategoryNode?,
    rows: List<PreferenceNode>,
    useLightweightCards: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    Column(modifier = modifier) {
        if (header != null && header.title.isNotBlank()) {
            Text(
                text = header.title,
                color = colors.primary,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                ),
                modifier = Modifier
                    .padding(start = 12.dp, top = 4.dp, bottom = 8.dp)
                    .semantics { heading() }
                    .graphicsLayer { alpha = if (header.enabled) 1f else 0.50f },
            )
        }

        val cardContent: @Composable () -> Unit = {
            Column(modifier = Modifier.fillMaxWidth()) {
                rows.forEachIndexed { index, rowNode ->
                    when (rowNode) {
                        is ClickableNode -> PreferenceClickableRow(node = rowNode)
                        is SwitchNode -> PreferenceSwitchRow(node = rowNode)
                        else -> Unit
                    }
                    if (index < rows.lastIndex) {
                        val hasLeadingIcon = when (rowNode) {
                            is ClickableNode -> rowNode.iconRes != null || rowNode.iconDrawable != null
                            is SwitchNode -> rowNode.iconRes != null || rowNode.iconDrawable != null
                            else -> false
                        }
                        // 按是否带左侧图标动态缩进发丝分割线，与条目正文左缘对齐
                        LiquidGlassDivider(
                            horizontalPadding = 0.dp,
                            modifier = Modifier.padding(
                                start = if (hasLeadingIcon) 62.dp else 16.dp,
                                end = 16.dp,
                            ),
                        )
                    }
                }
            }
        }

        if (useLightweightCards) {
            LightweightGlassCard(
                shape = ContinuousRoundedCornerShape(22.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                cardContent()
            }
        } else {
            LiquidGlassCard(
                shape = ContinuousRoundedCornerShape(22.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                cardContent()
            }
        }
    }
}

@Composable
private fun PreferenceClickableRow(node: ClickableNode) {
    val colors = ClashLiquidTheme.colors
    val enabled = node.enabled
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            // 禁用态保留足够对比度与 clickable(enabled = false) 语义，方便读屏与肉眼辨识
            .graphicsLayer { alpha = if (enabled) 1f else 0.50f }
            .then(
                if (enabled) {
                    Modifier
                        .liquidPressHighlight(interactionSource)
                        .focusable(interactionSource = interactionSource)
                } else {
                    Modifier
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
            ) {
                node.onClick?.invoke()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PreferenceLeadingBadge(
            iconRes = node.iconRes,
            iconDrawable = node.iconDrawable,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = node.title.toString(),
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 20.sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val summary = node.summary
            if (!summary.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary.toString(),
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

@Composable
private fun PreferenceSwitchRow(node: SwitchNode) {
    val colors = ClashLiquidTheme.colors
    val enabled = node.enabled
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            // 行级统一施加 0.50f 禁用透明度，内部纯展示开关不再二次叠乘透明度（避免只剩 13.8% 近乎隐形）
            .graphicsLayer { alpha = if (enabled) 1f else 0.50f }
            .then(
                if (enabled) {
                    Modifier
                        .liquidPressHighlight(interactionSource)
                        .focusable(interactionSource = interactionSource)
                } else {
                    Modifier
                }
            )
            .toggleable(
                value = node.checked,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { node.onToggle?.invoke() },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PreferenceLeadingBadge(
            iconRes = node.iconRes,
            iconDrawable = node.iconDrawable,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            val title = node.title
            if (!title.isNullOrBlank()) {
                Text(
                    text = title.toString(),
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val summary = node.summary
            if (!summary.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary.toString(),
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        // 行容器已接管 toggleable(enabled) 与 0.50f 禁用透明度，此处开关仅负责展示状态避免双重透明叠加；
        // 异步初始值就绪前关闭位移动画，防止返回或初次打开页面时出现“关→开”误动画
        LiquidGlassSwitch(
            checked = node.checked,
            onCheckedChange = null,
            enabled = true,
            animate = node.initialized,
        )
    }
}

@Composable
private fun PreferenceLeadingBadge(
    @DrawableRes iconRes: Int?,
    iconDrawable: Drawable?,
) {
    when {
        iconRes != null -> {
            LiquidIconBadge(
                painter = painterResource(iconRes),
                size = 34.dp,
                glyphScale = 0.56f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        iconDrawable != null -> {
            LiquidIconBadge(
                size = 34.dp,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            ) { glyphColor ->
                // 在绘制外缓存着色后的 Drawable 副本，避免 Canvas 每一帧重复 mutate/wrap 分配对象
                val tintArgb = glyphColor.toArgb()
                val tintedDrawable = remember(iconDrawable, tintArgb) {
                    val copied = iconDrawable.constantState?.newDrawable()?.mutate()
                        ?: iconDrawable.mutate()
                    DrawableCompat.wrap(copied).also { wrapped ->
                        DrawableCompat.setTint(wrapped, tintArgb)
                    }
                }
                Canvas(modifier = Modifier.size(19.dp)) {
                    drawIntoCanvas { canvas ->
                        val widthPx = size.width.roundToInt()
                        val heightPx = size.height.roundToInt()
                        if (tintedDrawable.bounds.width() != widthPx || tintedDrawable.bounds.height() != heightPx) {
                            tintedDrawable.setBounds(0, 0, widthPx, heightPx)
                        }
                        tintedDrawable.draw(canvas.nativeCanvas)
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
    }
}
