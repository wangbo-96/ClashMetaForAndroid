package com.github.kr328.clash.design.compose.glass

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Apple iOS 连续曲率圆角（`CALayerCornerCurve.continuous` / SwiftUI `RoundedRectangle(style: .continuous)`）
 * 的标准外延系数：`p = 1.528665 * R`，即圆角从距顶点 `1.528665 * R` 处开始以零曲率平滑切入。
 */
private const val IOS_CONTINUOUS_EXTENSION = 0.528665f

/**
 * 仿 iOS 连续曲率圆角矩形（严格 G2 曲率连续，继承 Compose [CornerBasedShape]）：
 * - 直线边缘与圆角衔接处曲率为 0（满足严格 G2 连续，消除传统圆弧圆角在切点处的视觉折角）；
 * - 三次贝塞尔过渡段与中间圆弧衔接处曲率严格等于 `1 / R`（同样满足严格 G2 连续）；
 * - 继承 [CornerBasedShape]，原生兼容 `com.kyant.backdrop` 光学透镜折射、`MaterialTheme.shapes`、
 *   阴影、裁剪与四边非对称圆角（如顶部圆角 BottomSheet），并自动处理 RTL 镜像与胶囊极限退化。
 */
@Immutable
class ContinuousRoundedCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomEnd = bottomEnd,
    bottomStart = bottomStart,
) {
    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect.Zero)
        }
        if (topStart + topEnd + bottomEnd + bottomStart <= 0f) {
            return Outline.Rectangle(size.toRect())
        }

        val tl = if (layoutDirection == LayoutDirection.Ltr) topStart else topEnd
        val tr = if (layoutDirection == LayoutDirection.Ltr) topEnd else topStart
        val br = if (layoutDirection == LayoutDirection.Ltr) bottomEnd else bottomStart
        val bl = if (layoutDirection == LayoutDirection.Ltr) bottomStart else bottomEnd

        // 正圆与全胶囊（四角半径均不小于最短边的一半）不存在 G2 贝塞尔过渡段，
        // 直接返回 Outline.Rounded 走硬件圆角与原生裁剪快路径，避免泛型 Path 额外光栅化开销。
        val halfMin = min(size.width, size.height) * 0.5f
        if (tl >= halfMin - 0.01f &&
            tr >= halfMin - 0.01f &&
            br >= halfMin - 0.01f &&
            bl >= halfMin - 0.01f
        ) {
            return Outline.Rounded(
                RoundRect(
                    rect = size.toRect(),
                    cornerRadius = CornerRadius(halfMin, halfMin),
                )
            )
        }

        val path = Path()
        buildIosContinuousRoundedRectPath(
            outPath = path,
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = size.height,
            topLeftRadius = tl,
            topRightRadius = tr,
            bottomRightRadius = br,
            bottomLeftRadius = bl,
        )
        return Outline.Generic(path)
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): ContinuousRoundedCornerShape = ContinuousRoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ContinuousRoundedCornerShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        return result
    }

    override fun toString(): String {
        return "ContinuousRoundedCornerShape(topStart=$topStart, topEnd=$topEnd, bottomEnd=$bottomEnd, bottomStart=$bottomStart)"
    }
}

/**
 * 全应用统一的 iOS 连续曲率全胶囊形态（等价于 `RoundedCornerShape(50)` 的连续曲率版本）。
 */
val ContinuousCapsuleShape: ContinuousRoundedCornerShape = ContinuousRoundedCornerShape(percent = 50)

fun ContinuousRoundedCornerShape(corner: CornerSize): ContinuousRoundedCornerShape =
    ContinuousRoundedCornerShape(corner, corner, corner, corner)

fun ContinuousRoundedCornerShape(size: Dp): ContinuousRoundedCornerShape =
    ContinuousRoundedCornerShape(CornerSize(size))

fun ContinuousRoundedCornerShape(size: Float): ContinuousRoundedCornerShape =
    ContinuousRoundedCornerShape(CornerSize(size))

fun ContinuousRoundedCornerShape(percent: Int): ContinuousRoundedCornerShape =
    ContinuousRoundedCornerShape(CornerSize(percent))

fun ContinuousRoundedCornerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = 0.dp,
    bottomEnd: Dp = 0.dp,
    bottomStart: Dp = 0.dp,
): ContinuousRoundedCornerShape = ContinuousRoundedCornerShape(
    topStart = CornerSize(topStart),
    topEnd = CornerSize(topEnd),
    bottomEnd = CornerSize(bottomEnd),
    bottomStart = CornerSize(bottomStart),
)

fun ContinuousRoundedCornerShape(
    topStart: Float = 0f,
    topEnd: Float = 0f,
    bottomEnd: Float = 0f,
    bottomStart: Float = 0f,
): ContinuousRoundedCornerShape = ContinuousRoundedCornerShape(
    topStart = CornerSize(topStart),
    topEnd = CornerSize(topEnd),
    bottomEnd = CornerSize(bottomEnd),
    bottomStart = CornerSize(bottomStart),
)

fun ContinuousRoundedCornerShape(
    topStartPercent: Int = 0,
    topEndPercent: Int = 0,
    bottomEndPercent: Int = 0,
    bottomStartPercent: Int = 0,
): ContinuousRoundedCornerShape = ContinuousRoundedCornerShape(
    topStart = CornerSize(topStartPercent),
    topEnd = CornerSize(topEndPercent),
    bottomEnd = CornerSize(bottomEndPercent),
    bottomStart = CornerSize(bottomStartPercent),
)

/**
 * 单个连续曲率角的预计算几何参数（相对于角顶点，顺时针单位映射后复用）：
 * - [p]：从顶点沿直边向外延伸的切入距离（最大为 `1.528665 * r`）；
 * - [p1] / [p2]：直边上第一、二控制点距顶点的距离（与起点共线，确保切点处曲率为 0）；
 * - [p3x] / [p3y]：三次贝塞尔段汇入圆弧的切点坐标；
 * - [alphaDeg]：圆弧单侧内缩角（圆弧实际跨度为 `90 - 2 * alphaDeg`）。
 */
private data class G2CornerGeometry(
    val r: Float,
    val p: Float,
    val p1: Float,
    val p2: Float,
    val p3x: Float,
    val p3y: Float,
    val alphaDeg: Float,
    val hasBezierTransition: Boolean,
)

/**
 * 根据半径 [radius] 与该角两侧可用边长预算 [edgeBudget]，求解严格 G2 曲率连续的三次贝塞尔 + 圆弧参数：
 * 令 `u = tan(alpha / 2)`，在满足 `a = 2b`（与 Apple UIKit 连续角比例一致）且圆弧切点处曲率 `k(1) = 1 / R` 时，
 * 外延比例 `e = p / R - 1` 满足单调递增方程 `1.25 * u + 2.25 * u^3 = e`，用 5 次牛顿迭代即可达到浮点精度。
 */
private fun solveG2CornerGeometry(radius: Float, edgeBudget: Float): G2CornerGeometry {
    if (radius <= 0.001f || edgeBudget <= 0.001f) {
        return G2CornerGeometry(0f, 0f, 0f, 0f, 0f, 0f, 0f, false)
    }

    val r = radius.coerceAtMost(edgeBudget)
    val maxRunUp = r * (1f + IOS_CONTINUOUS_EXTENSION)
    val p = min(maxRunUp, edgeBudget)
    val extension = (p / r - 1f).coerceAtLeast(0f)

    if (extension <= 1e-4f) {
        return G2CornerGeometry(
            r = r,
            p = r,
            p1 = r,
            p2 = r,
            p3x = r,
            p3y = 0f,
            alphaDeg = 0f,
            hasBezierTransition = false,
        )
    }

    // 求解 1.25 * u + 2.25 * u^3 = extension，其中 u = tan(alpha / 2) ∈ (0, tan(22.5°)]
    var u = (extension / 1.25f).coerceIn(0f, 0.41421356f)
    repeat(5) {
        val u2 = u * u
        val f = 1.25f * u + 2.25f * u2 * u - extension
        val df = 1.25f + 6.75f * u2
        u = (u - f / df).coerceIn(0f, 0.41421356f)
    }

    val alphaRad = 2.0 * atan(u.toDouble())
    val alphaDeg = (alphaRad * 180.0 / PI).toFloat()
    val sinAlpha = sin(alphaRad).toFloat()
    val cosAlpha = cos(alphaRad).toFloat()

    // b = (3/4) * R * u * (1 + u^2)，a = 2 * b，确保切入直边曲率为 0 且汇入圆弧曲率严格为 1/R
    val b = 0.75f * r * u * (1f + u * u)
    val p2 = r * (1f - u)
    val p1 = p2 + b
    val p3x = r * (1f - sinAlpha)
    val p3y = r * (1f - cosAlpha)

    return G2CornerGeometry(
        r = r,
        p = p,
        p1 = p1,
        p2 = p2,
        p3x = p3x,
        p3y = p3y,
        alphaDeg = alphaDeg,
        hasBezierTransition = true,
    )
}

/**
 * 按 Apple iOS 连续曲率（G2）几何规范构建闭合并顺时针绕行的圆角矩形路径，
 * 可直接被 [ContinuousRoundedCornerShape]、[LiquidIconBadge] 等绘制组件复用。
 */
fun buildIosContinuousRoundedRectPath(
    outPath: Path,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    topLeftRadius: Float,
    topRightRadius: Float = topLeftRadius,
    bottomRightRadius: Float = topLeftRadius,
    bottomLeftRadius: Float = topLeftRadius,
) {
    outPath.reset()
    val w = right - left
    val h = bottom - top
    if (w <= 0f || h <= 0f) return

    val rTL = topLeftRadius.coerceAtLeast(0f)
    val rTR = topRightRadius.coerceAtLeast(0f)
    val rBR = bottomRightRadius.coerceAtLeast(0f)
    val rBL = bottomLeftRadius.coerceAtLeast(0f)

    if (rTL + rTR + rBR + rBL <= 0.001f) {
        outPath.addRect(Rect(left, top, right, bottom))
        return
    }

    // 相邻圆角按半径比例瓜分公共边，彻底防止非对称圆角（如仅顶部圆角的弹窗）出现边长越界自交
    fun edgeShare(edgeLen: Float, selfR: Float, neighborR: Float): Float {
        if (selfR <= 0f) return 0f
        val sum = selfR + neighborR
        return if (sum > 0f) edgeLen * (selfR / sum) else edgeLen
    }

    val tl = solveG2CornerGeometry(
        radius = rTL,
        edgeBudget = min(edgeShare(w, rTL, rTR), edgeShare(h, rTL, rBL)),
    )
    val tr = solveG2CornerGeometry(
        radius = rTR,
        edgeBudget = min(edgeShare(w, rTR, rTL), edgeShare(h, rTR, rBR)),
    )
    val br = solveG2CornerGeometry(
        radius = rBR,
        edgeBudget = min(edgeShare(w, rBR, rBL), edgeShare(h, rBR, rTR)),
    )
    val bl = solveG2CornerGeometry(
        radius = rBL,
        edgeBudget = min(edgeShare(w, rBL, rBR), edgeShare(h, rBL, rTL)),
    )

    // 1. 顶部直边起点（从左上角切出点出发，顺时针绘制）
    outPath.moveTo(left + tl.p, top)
    outPath.lineTo(right - tr.p, top)

    // 2. 右上角（Top-Right）
    if (tr.r > 0f) {
        if (tr.hasBezierTransition) {
            outPath.cubicTo(
                right - tr.p1, top,
                right - tr.p2, top,
                right - tr.p3x, top + tr.p3y,
            )
        }
        val sweep = (90f - 2f * tr.alphaDeg).coerceAtLeast(0f)
        if (sweep > 0.01f) {
            outPath.arcTo(
                rect = Rect(right - 2f * tr.r, top, right, top + 2f * tr.r),
                startAngleDegrees = -90f + tr.alphaDeg,
                sweepAngleDegrees = sweep,
                forceMoveTo = false,
            )
        }
        if (tr.hasBezierTransition) {
            outPath.cubicTo(
                right, top + tr.p2,
                right, top + tr.p1,
                right, top + tr.p,
            )
        }
    }

    // 3. 右侧直边 -> 右下角（Bottom-Right）
    outPath.lineTo(right, bottom - br.p)
    if (br.r > 0f) {
        if (br.hasBezierTransition) {
            outPath.cubicTo(
                right, bottom - br.p1,
                right, bottom - br.p2,
                right - br.p3y, bottom - br.p3x,
            )
        }
        val sweep = (90f - 2f * br.alphaDeg).coerceAtLeast(0f)
        if (sweep > 0.01f) {
            outPath.arcTo(
                rect = Rect(right - 2f * br.r, bottom - 2f * br.r, right, bottom),
                startAngleDegrees = br.alphaDeg,
                sweepAngleDegrees = sweep,
                forceMoveTo = false,
            )
        }
        if (br.hasBezierTransition) {
            outPath.cubicTo(
                right - br.p2, bottom,
                right - br.p1, bottom,
                right - br.p, bottom,
            )
        }
    }

    // 4. 底部直边 -> 左下角（Bottom-Left）
    outPath.lineTo(left + bl.p, bottom)
    if (bl.r > 0f) {
        if (bl.hasBezierTransition) {
            outPath.cubicTo(
                left + bl.p1, bottom,
                left + bl.p2, bottom,
                left + bl.p3x, bottom - bl.p3y,
            )
        }
        val sweep = (90f - 2f * bl.alphaDeg).coerceAtLeast(0f)
        if (sweep > 0.01f) {
            outPath.arcTo(
                rect = Rect(left, bottom - 2f * bl.r, left + 2f * bl.r, bottom),
                startAngleDegrees = 90f + bl.alphaDeg,
                sweepAngleDegrees = sweep,
                forceMoveTo = false,
            )
        }
        if (bl.hasBezierTransition) {
            outPath.cubicTo(
                left, bottom - bl.p2,
                left, bottom - bl.p1,
                left, bottom - bl.p,
            )
        }
    }

    // 5. 左侧直边 -> 左上角（Top-Left）
    outPath.lineTo(left, top + tl.p)
    if (tl.r > 0f) {
        if (tl.hasBezierTransition) {
            outPath.cubicTo(
                left, top + tl.p1,
                left, top + tl.p2,
                left + tl.p3y, top + tl.p3x,
            )
        }
        val sweep = (90f - 2f * tl.alphaDeg).coerceAtLeast(0f)
        if (sweep > 0.01f) {
            outPath.arcTo(
                rect = Rect(left, top, left + 2f * tl.r, top + 2f * tl.r),
                startAngleDegrees = 180f + tl.alphaDeg,
                sweepAngleDegrees = sweep,
                forceMoveTo = false,
            )
        }
        if (tl.hasBezierTransition) {
            outPath.cubicTo(
                left + tl.p2, top,
                left + tl.p1, top,
                left + tl.p, top,
            )
        }
    }

    outPath.close()
}

/**
 * 将 Compose [Outline] 写入 [outPath]（默认新建），供玻璃引擎与各卡片/控件复用，消除重复转换逻辑。
 */
internal fun Outline.toClipPath(outPath: Path = Path()): Path {
    outPath.reset()
    when (this) {
        is Outline.Rectangle -> outPath.addRect(rect)
        is Outline.Rounded -> outPath.addRoundRect(roundRect)
        is Outline.Generic -> outPath.addPath(path)
    }
    return outPath
}
