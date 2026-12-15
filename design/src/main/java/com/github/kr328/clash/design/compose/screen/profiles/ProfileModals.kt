package com.github.kr328.clash.design.compose.screen.profiles

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.service.model.Profile
import com.kyant.backdrop.Backdrop
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter

private val ActionRowShape = ContinuousRoundedCornerShape(14.dp)
private val QrModalShape = ContinuousRoundedCornerShape(28.dp)
private val QrCardShape = ContinuousRoundedCornerShape(16.dp)

/**
 * 通过全局树内 [LiquidModalHostState] 弹出配置项操作底部抽屉（Layer 3，实时折射页面 Backdrop）：
 * 支持更新、编辑、复制配置、复制订阅链接（URL/外部配置）、二维码分享与红色危险删除操作。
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
    val context = LocalContext.current
    val toastHostState = LocalLiquidToastHostState.current
    val isNight = LocalIsNight.current
    val glassTier = LocalGlassRenderTier.current
    val canCopySubscriptionUrl = (profile.type == Profile.Type.Url || profile.type == Profile.Type.External) &&
        profile.source.isNotBlank()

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

        if (canCopySubscriptionUrl) {
            HorizontalDivider(
                thickness = 1.dp,
                color = dividerColor,
                modifier = Modifier.padding(start = 52.dp, end = 4.dp),
            )
            ProfileActionRow(
                iconVector = Icons.Rounded.Link,
                label = stringResource(R.string.copy_subscription_url),
                danger = false,
                dangerColor = dangerColor,
                onClick = {
                    onDismiss()
                    val copied = runCatching {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText(profile.name, profile.source))
                        clipboard != null
                    }.getOrDefault(false)
                    if (copied) {
                        toastHostState.enqueue(context.getString(R.string.profile_url_copied))
                    }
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
    iconRes: Int? = null,
    iconVector: ImageVector? = null,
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
        val badgeTone = if (danger) LiquidBadgeTone.Danger else LiquidBadgeTone.Primary
        if (iconVector != null) {
            LiquidIconBadge(
                icon = iconVector,
                contentDescription = null,
                size = 34.dp,
                glyphScale = 0.53f,
                tone = badgeTone,
                shape = LiquidBadgeShape.Squircle,
            )
        } else if (iconRes != null) {
            LiquidIconBadge(
                painter = painterResource(iconRes),
                contentDescription = null,
                size = 34.dp,
                glyphScale = 0.53f,
                tone = badgeTone,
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
    val configuration = LocalConfiguration.current
    // 按屏幕高度动态限制二维码最大尺寸，并配合中间区域滚动，防止横屏或小屏裁切底部关闭按钮
    val maxQrSize = (configuration.screenHeightDp.dp * 0.48f).coerceIn(140.dp, 260.dp)

    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .widthIn(min = 260.dp, max = 380.dp)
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            // 始终保留高对比纯白圆角静默区，确保暗黑模式下扫码识别率 100%
            Box(
                modifier = Modifier
                    .sizeIn(maxWidth = maxQrSize, maxHeight = maxQrSize)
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
