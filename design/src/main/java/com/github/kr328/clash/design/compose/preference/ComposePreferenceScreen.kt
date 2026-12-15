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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidTopBar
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
) : PreferenceNode {
    var title: CharSequence? by mutableStateOf(initialTitle)
    var iconRes: Int? by mutableStateOf(initialIconRes)
    var iconDrawable: Drawable? by mutableStateOf(null)
    var summary: CharSequence? by mutableStateOf(initialSummary)
    var checked: Boolean by mutableStateOf(false)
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
                flushCard()
                sections.add(PreferenceSection.TipsBanner(node))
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

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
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
                start = 16.dp,
                end = 16.dp,
                top = topBarClearance + 8.dp,
                bottom = navBarBottom + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = sections,
                key = { it.key },
            ) { section ->
                when (section) {
                    is PreferenceSection.TipsBanner -> {
                        PreferenceTipsBanner(node = section.node)
                    }
                    is PreferenceSection.GroupedCard -> {
                        PreferenceGroupCard(
                            header = section.header,
                            rows = section.rows,
                            useLightweightCards = useLightweightCards,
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
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
private fun PreferenceTipsBanner(node: TipsNode) {
    val colors = ClashLiquidTheme.colors
    val text = node.text ?: return
    val annotated = remember(text) { text.toComposeAnnotatedString() }

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (node.enabled) 1f else 0.33f },
    ) {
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
}

@Composable
private fun PreferenceGroupCard(
    header: CategoryNode?,
    rows: List<PreferenceNode>,
    useLightweightCards: Boolean,
) {
    val colors = ClashLiquidTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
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
                    .graphicsLayer { alpha = if (header.enabled) 1f else 0.33f },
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
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = colors.cardBorder.copy(alpha = 0.55f),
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.33f }
            .then(
                if (enabled) {
                    Modifier
                        .focusable()
                        .clickable(role = Role.Button) {
                            node.onClick?.invoke()
                        }
                } else {
                    Modifier
                }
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
            imageVector = Icons.Rounded.ChevronRight,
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.33f }
            .then(
                if (enabled) {
                    Modifier
                        .focusable()
                        .toggleable(
                            value = node.checked,
                            enabled = true,
                            role = Role.Switch,
                            onValueChange = { node.onToggle?.invoke() },
                        )
                } else {
                    Modifier
                }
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
        Switch(
            checked = node.checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceVariant,
                uncheckedBorderColor = colors.cardBorder,
            ),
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
                val tintArgb = android.graphics.Color.argb(
                    (glyphColor.alpha * 255f).roundToInt(),
                    (glyphColor.red * 255f).roundToInt(),
                    (glyphColor.green * 255f).roundToInt(),
                    (glyphColor.blue * 255f).roundToInt(),
                )
                Canvas(modifier = Modifier.size(19.dp)) {
                    drawIntoCanvas { canvas ->
                        val wrapped = DrawableCompat.wrap(iconDrawable.mutate())
                        DrawableCompat.setTint(wrapped, tintArgb)
                        wrapped.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
                        wrapped.draw(canvas.nativeCanvas)
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
    }
}
