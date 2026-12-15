package com.github.kr328.clash.design.compose.screen.profiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidModalHostState
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.kyant.backdrop.Backdrop
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.min

private val ActionRowShape = ContinuousRoundedCornerShape(14.dp)
private val QrModalShape = ContinuousRoundedCornerShape(28.dp)
private val QrCardShape = ContinuousRoundedCornerShape(16.dp)

/**
 * 通过全局树内 [LiquidModalHostState] 弹出配置项操作底部抽屉（Layer 3，实时折射页面 Backdrop）：
 * 完整保留 Update / Edit / Duplicate / Share QR Code / Delete 五项可见性判定与红色危险删除徽章。
 */
internal fun showProfileActionSheet(
    modalHostState: LiquidModalHostState,
    context: Context,
    profile: ProfileCardUiModel,
    actions: ProfilesScreenActions,
) {
    val subtitle = formatProfileSheetSubtitle(context, profile)
    modalHostState.showBottomSheet(
        title = profile.name,
        subtitle = subtitle,
        cancellable = true,
    ) { dismiss ->
        ProfileActionSheetBody(
            profile = profile,
            actions = actions,
            onDismiss = dismiss,
        )
    }
}

@Composable
private fun ProfileActionSheetBody(
    profile: ProfileCardUiModel,
    actions: ProfilesScreenActions,
    onDismiss: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val glassTier = LocalGlassRenderTier.current

    val dividerColor = when {
        glassTier == GlassRenderTier.Off -> colors.cardBorder
        isNight -> Color.White.copy(alpha = 30f / 255f)
        else -> Color.Black.copy(alpha = 24f / 255f)
    }
    val dangerColor = if (isNight) Color(0xFFF87171) else colors.error

    HorizontalDivider(
        thickness = 1.dp,
        color = dividerColor,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = 6.dp, bottom = 4.dp),
    ) {
        if (profile.canUpdate) {
            ProfileActionRow(
                iconRes = R.drawable.ic_baseline_update,
                label = stringResource(R.string.update),
                danger = false,
                dangerColor = dangerColor,
                onClick = {
                    onDismiss()
                    actions.onUpdateProfile(profile)
                },
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = dividerColor,
                modifier = Modifier.padding(start = 52.dp, end = 4.dp),
            )
        }

        ProfileActionRow(
            iconRes = R.drawable.ic_baseline_edit,
            label = stringResource(R.string.edit),
            danger = false,
            dangerColor = dangerColor,
            onClick = {
                onDismiss()
                actions.onEditProfile(profile)
            },
        )

        if (profile.canDuplicate) {
            HorizontalDivider(
                thickness = 1.dp,
                color = dividerColor,
                modifier = Modifier.padding(start = 52.dp, end = 4.dp),
            )
            ProfileActionRow(
                iconRes = R.drawable.ic_baseline_content_copy,
                label = stringResource(R.string.duplicate),
                danger = false,
                dangerColor = dangerColor,
                onClick = {
                    onDismiss()
                    actions.onDuplicateProfile(profile)
                },
            )
        }

        if (profile.canShareQrCode) {
            HorizontalDivider(
                thickness = 1.dp,
                color = dividerColor,
                modifier = Modifier.padding(start = 52.dp, end = 4.dp),
            )
            ProfileActionRow(
                iconRes = R.drawable.baseline_qr_code_scanner,
                label = stringResource(R.string.share_qr_code),
                danger = false,
                dangerColor = dangerColor,
                onClick = {
                    onDismiss()
                    actions.onShareQrCode(profile)
                },
            )
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = dividerColor,
            modifier = Modifier.padding(vertical = 4.dp),
        )

        ProfileActionRow(
            iconRes = R.drawable.ic_outline_delete,
            label = stringResource(R.string.delete),
            danger = true,
            dangerColor = dangerColor,
            onClick = {
                onDismiss()
                actions.onDeleteProfile(profile)
            },
        )
    }
}

@Composable
private fun ProfileActionRow(
    iconRes: Int,
    label: String,
    danger: Boolean,
    dangerColor: Color,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val highlightColor = when {
        pressed -> if (danger) {
            dangerColor.copy(alpha = if (isNight) 0.16f else 0.10f)
        } else {
            colors.primary.copy(alpha = if (isNight) 0.16f else 0.09f)
        }
        focused -> colors.primary.copy(alpha = if (isNight) 0.14f else 0.08f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(ActionRowShape)
            .background(highlightColor)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (danger) {
            DangerSquircleBadge(
                iconRes = iconRes,
                dangerColor = dangerColor,
            )
        } else {
            LiquidIconBadge(
                painter = painterResource(iconRes),
                contentDescription = null,
                size = 34.dp,
                glyphScale = 0.53f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = label,
            color = if (danger) dangerColor else colors.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 删除危险操作专用 34dp 红调液态玻璃 Squircle 徽章（1:1 复刻原 `DangerSquircleBadgeDrawable`）。
 */
@Composable
private fun DangerSquircleBadge(
    iconRes: Int,
    dangerColor: Color,
) {
    val isNight = LocalIsNight.current

    Box(
        modifier = Modifier
            .size(34.dp)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val minSide = min(w, h)
                val rimWidthPx = 1.05.dp.toPx()
                val halfRim = rimWidthPx * 0.5f
                val corner = minSide * 0.285f

                val badgePath = Path().also {
                    buildProfileSquirclePath(it, 0f, 0f, w, h, corner)
                }
                val rimPath = Path().also {
                    buildProfileSquirclePath(
                        it,
                        halfRim,
                        halfRim,
                        w - halfRim,
                        h - halfRim,
                        (corner - halfRim).coerceAtLeast(2f),
                    )
                }

                val bodyBrush = if (isNight) {
                    val base = Color(0xFF22181A)
                    Brush.verticalGradient(
                        0f to lerp(base, dangerColor, 0.34f).copy(alpha = 204f / 255f),
                        0.52f to lerp(base, dangerColor, 0.22f).copy(alpha = 178f / 255f),
                        1f to lerp(base, dangerColor, 0.28f).copy(alpha = 196f / 255f),
                    )
                } else {
                    Brush.verticalGradient(
                        0f to lerp(Color.White, dangerColor, 0.14f).copy(alpha = 232f / 255f),
                        0.52f to lerp(Color.White, dangerColor, 0.21f).copy(alpha = 214f / 255f),
                        1f to lerp(Color.White, dangerColor, 0.17f).copy(alpha = 226f / 255f),
                    )
                }

                val domeInsetX = minSide * 0.08f
                val domeTop = 0.8.dp.toPx()
                val domeBottom = h * 0.48f
                val domeBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 42f else 128f) / 255f),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeBottom.coerceAtLeast(domeTop + 1f),
                )

                val rimBrush = Brush.linearGradient(
                    0f to if (isNight) {
                        lerp(dangerColor, Color.White, 0.55f).copy(alpha = 152f / 255f)
                    } else {
                        Color.White.copy(alpha = 242f / 255f)
                    },
                    0.5f to dangerColor.copy(alpha = (if (isNight) 72f else 66f) / 255f),
                    1f to if (isNight) {
                        lerp(dangerColor, Color.White, 0.35f).copy(alpha = 112f / 255f)
                    } else {
                        lerp(dangerColor, Color.White, 0.72f).copy(alpha = 196f / 255f)
                    },
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                onDrawBehind {
                    clipPath(badgePath) {
                        drawPath(path = badgePath, brush = bodyBrush)
                        val domeH = (domeBottom - domeTop).coerceAtLeast(1f)
                        if (w > domeInsetX * 2f) {
                            drawRoundRect(
                                brush = domeBrush,
                                topLeft = Offset(domeInsetX, domeTop),
                                size = Size(w - domeInsetX * 2f, domeH),
                                cornerRadius = CornerRadius(domeH * 0.6f, domeH * 0.6f),
                            )
                        }
                    }
                    drawPath(
                        path = rimPath,
                        brush = rimBrush,
                        style = Stroke(width = rimWidthPx),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = dangerColor,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 将配置订阅 URL 编码为正方形二维码位图（纯 Kotlin + ZXing Core，供配置分享弹窗展示）。
 */
fun generateProfileQrCodeBitmap(
    content: String,
    sizePx: Int = 768,
): Bitmap? {
    if (content.isBlank() || sizePx <= 0) return null
    return try {
        val matrix = QRCodeWriter().encode(
            content,
            BarcodeFormat.QR_CODE,
            sizePx,
            sizePx,
            mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"),
        )
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) {
                AndroidColor.BLACK
            } else {
                AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    } catch (_: WriterException) {
        null
    }
}

/**
 * 配置订阅链接二维码分享液态玻璃弹窗面板（经由 `showLiquidCustomModal` 在 Layer 3 展示）。
 */
@Composable
fun ProfileQrCodeModalContent(
    profileName: String,
    qrBitmap: ImageBitmap,
    backdrop: Backdrop,
    onClose: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors

    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(min = 280.dp, max = 380.dp)
            .fillMaxWidth()
            .clashLiquidGlass(
                shape = QrModalShape,
                backdrop = backdrop,
                spec = LiquidGlassSpecs.Modal,
            )
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.share_qr_code),
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (profileName.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = profileName,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 始终保留高对比纯白圆角静默区，确保暗黑模式下扫码识别率 100%
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .sizeIn(maxWidth = 260.dp, maxHeight = 260.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(QrCardShape)
                .background(Color.White)
                .padding(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = qrBitmap,
                contentDescription = stringResource(R.string.share_qr_code),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.close),
                onClick = onClose,
                emphasized = true,
                backdrop = backdrop,
            )
        }
    }
}
