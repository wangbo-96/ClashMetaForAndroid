package com.github.kr328.clash.design.component

import android.graphics.Color
import android.graphics.Path
import android.graphics.Rect
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import com.github.kr328.clash.core.model.Proxy
import com.github.kr328.clash.design.model.ProxyState
import kotlin.math.absoluteValue

/**
 * 代理节点卡片的绘制状态：
 * 负责跟踪选中态的液态宝石平滑过渡进度，以及延迟语义胶囊的文字/填充/描边着色。
 */
class ProxyViewState(
    val config: ProxyViewConfig,
    val proxy: Proxy,
    private val parent: ProxyState,
    private val link: ProxyState?,
) {
    val paint = TextPaint()
    val rect = Rect()
    val path = Path()

    var title: String = ""
    var subtitle: String = ""
    var delayText: String = ""
    var background: Int = config.unselectedBackground
    var controls: Int = config.unselectedControl
    var subtextControls: Int = config.unselectedSubtextControl
    var delayColor: Int = config.unselectedSubtextControl
    var delayPillBackground: Int = Color.TRANSPARENT
    var delayPillStroke: Int = Color.TRANSPARENT
    var isSelected: Boolean = false
    var selectedProgress: Float = 0f

    private var delay: Int = Int.MIN_VALUE
    private var selected: Boolean = false
    private var parentNow: String = ""
    private var linkNow: String? = null

    private var lastFrameTime = System.currentTimeMillis()

    fun update(snap: Boolean): Boolean {
        val frameTime = System.currentTimeMillis()
        var invalidate = false

        if (proxy.isGroup) {
            title = proxy.name

            if (link == null) {
                subtitle = proxy.type
            } else {
                if (linkNow !== link.now) {
                    linkNow = link.now

                    subtitle = "%s(%s)".format(
                        proxy.type,
                        link.now.ifEmpty { "*" }
                    )
                }
            }
        } else {
            title = proxy.title
            subtitle = proxy.subtitle
        }

        if (delay != proxy.delay) {
            delay = proxy.delay
            delayText = if (proxy.delay in 1..Short.MAX_VALUE) "${proxy.delay} ms" else ""
        }

        if (parentNow !== parent.now) {
            parentNow = parent.now
            selected = proxy.name == parent.now
        }

        isSelected = selected
        val targetProgress = if (selected) 1f else 0f
        if (snap) {
            selectedProgress = targetProgress
        } else if (selectedProgress != targetProgress) {
            val deltaMs = (frameTime - lastFrameTime).coerceIn(1L, 48L)
            val step = deltaMs / TRANSITION_DURATION_MS
            val diff = targetProgress - selectedProgress
            selectedProgress = if (diff.absoluteValue <= step) {
                targetProgress
            } else {
                (selectedProgress + if (diff > 0f) step else -step).coerceIn(0f, 1f)
            }
            if (selectedProgress != targetProgress) {
                invalidate = true
            }
        }

        val p = selectedProgress
        background = ColorUtils.blendARGB(config.unselectedBackground, config.selectedBackground, p)
        controls = ColorUtils.blendARGB(config.unselectedControl, config.selectedControl, p)
        val selectedSubtext = ColorUtils.setAlphaComponent(config.selectedControl, 218)
        subtextControls = ColorUtils.blendARGB(config.unselectedSubtextControl, selectedSubtext, p)
        resolveDelayPillStyle(p)

        lastFrameTime = frameTime
        return invalidate
    }

    /**
     * 按延迟区间计算胶囊语义色：
     * - 未选中：≤100ms 薄荷绿 / ≤300ms 琥珀黄 / >300ms 珊瑚红（浅色加深、暗夜提亮保证锐利对比）；
     * - 选中态：切换为透白磨砂玻璃胶囊 + 纯白文字，并随 selectedProgress 平滑过渡。
     */
    private fun resolveDelayPillStyle(progress: Float) {
        if (delay !in 1..Short.MAX_VALUE) {
            delayColor = config.unselectedSubtextControl
            delayPillBackground = Color.TRANSPARENT
            delayPillStroke = Color.TRANSPARENT
            return
        }

        val semanticBase = when {
            delay <= 100 -> config.delayFastColor
            delay <= 300 -> config.delayMediumColor
            else -> config.delaySlowColor
        }

        val unselectedText = if (config.isNight) {
            ColorUtils.blendARGB(semanticBase, Color.WHITE, 0.30f)
        } else {
            ColorUtils.blendARGB(semanticBase, Color.BLACK, 0.22f)
        }
        val unselectedBg = ColorUtils.setAlphaComponent(
            semanticBase,
            if (config.isNight) 46 else 34
        )
        val unselectedStroke = ColorUtils.setAlphaComponent(
            semanticBase,
            if (config.isNight) 72 else 48
        )

        val selectedText = config.selectedControl
        val selectedBg = Color.argb(if (config.isNight) 62 else 68, 255, 255, 255)
        val selectedStroke = Color.argb(if (config.isNight) 104 else 118, 255, 255, 255)

        delayColor = ColorUtils.blendARGB(unselectedText, selectedText, progress)
        delayPillBackground = ColorUtils.blendARGB(unselectedBg, selectedBg, progress)
        delayPillStroke = ColorUtils.blendARGB(unselectedStroke, selectedStroke, progress)
    }

    companion object {
        private const val TRANSITION_DURATION_MS = 180f
    }
}
