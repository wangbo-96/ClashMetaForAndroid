package com.github.kr328.clash.design.compose.screen.profiles

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuDivider
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuHeader
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuItem
import com.github.kr328.clash.design.compose.components.LiquidAnchoredMenuOverlay
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.model.ProfileProvider
import com.github.kr328.clash.service.model.Profile
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CreateQrDebounceMs = 800L
private val ExternalProviderIconShape = ContinuousRoundedCornerShape(4.dp)
private val QrModalShape = ContinuousRoundedCornerShape(28.dp)
private val QrCardShape = ContinuousRoundedCornerShape(16.dp)

/**
 * 配置页「+」号新建配置液态玻璃悬浮菜单（经由 Layer 3 [LiquidAnchoredMenuOverlay] 弹出）：
 * - 收拢原 `NewProfileScreen` 的全部导入入口：文件、URL、扫码（含 800ms 防连点节流）、剪贴板与外部提供方；
 * - 外部提供方沿用单击启动导入、长按进入系统应用详情的完整交互。
 */
@Composable
internal fun CreateProfileMenuOverlay(
    expanded: Boolean,
    anchorBounds: Rect?,
    externalProviders: List<ProfileProvider.External>,
    onDismiss: () -> Unit,
    onCreateFromFile: () -> Unit,
    onCreateFromUrl: () -> Unit,
    onCreateFromQr: () -> Unit,
    onImportFromClipboard: () -> Unit,
    onSelectExternalProvider: (ProfileProvider.External) -> Unit,
    onExternalProviderLongClick: (ProfileProvider.External) -> Unit,
) {
    // 扫码节流时间戳与外部应用图标缓存保留在菜单宿主之外，避免重复打开菜单时重新解码或连点拉起多个相机页
    var lastQrLaunchElapsedMs by remember { mutableLongStateOf(0L) }
    val externalIconCache = remember { LruCache<String, ImageBitmap>(24) }

    LiquidAnchoredMenuOverlay(
        expanded = expanded,
        anchorBounds = anchorBounds,
        onDismiss = onDismiss,
    ) { dismiss ->
        LiquidAnchoredMenuHeader(title = stringResource(R.string.create_profile))

        LiquidAnchoredMenuItem(
            text = stringResource(R.string.import_from_file),
            leadingIcon = { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_attach_file),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                dismiss()
                onCreateFromFile()
            },
        )

        LiquidAnchoredMenuItem(
            text = stringResource(R.string.import_from_url),
            leadingIcon = { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_cloud_download),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                dismiss()
                onCreateFromUrl()
            },
        )

        LiquidAnchoredMenuItem(
            text = stringResource(R.string.import_from_qr),
            leadingIcon = { tint ->
                Icon(
                    painter = painterResource(R.drawable.baseline_qr_code_scanner),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                val now = SystemClock.elapsedRealtime()
                if (now - lastQrLaunchElapsedMs < CreateQrDebounceMs) return@LiquidAnchoredMenuItem
                lastQrLaunchElapsedMs = now
                dismiss()
                onCreateFromQr()
            },
        )

        LiquidAnchoredMenuItem(
            text = stringResource(R.string.import_from_clipboard),
            leadingIcon = { tint ->
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                dismiss()
                onImportFromClipboard()
            },
        )

        if (externalProviders.isNotEmpty()) {
            LiquidAnchoredMenuDivider()
            LiquidAnchoredMenuHeader(title = stringResource(R.string.external))

            for (provider in externalProviders) {
                LiquidAnchoredMenuItem(
                    text = provider.name,
                    leadingIcon = { tint ->
                        ExternalProviderMenuIcon(
                            provider = provider,
                            iconCache = externalIconCache,
                            fallbackTint = tint,
                        )
                    },
                    onClick = {
                        dismiss()
                        onSelectExternalProvider(provider)
                    },
                    onLongClick = {
                        dismiss()
                        onExternalProviderLongClick(provider)
                    },
                )
            }
        }
    }
}

/**
 * 异步解码外部提供方应用图标为 18dp 紧凑图标，解码期间或失败时回落为扩展图标，不阻塞主线程。
 */
@Composable
private fun ExternalProviderMenuIcon(
    provider: ProfileProvider.External,
    iconCache: LruCache<String, ImageBitmap>,
    fallbackTint: Color,
) {
    val drawable = provider.icon
    if (drawable == null) {
        Icon(
            painter = painterResource(R.drawable.ic_baseline_extension),
            contentDescription = null,
            tint = fallbackTint,
            modifier = Modifier.size(18.dp),
        )
        return
    }

    val density = LocalDensity.current
    val iconSizePx = remember(density) {
        with(density) { 18.dp.roundToPx().coerceIn(32, 128) }
    }
    val cacheKey = remember(provider, iconSizePx) {
        val base = provider.intent.component?.flattenToShortString()
            ?: "${provider.name}|${provider.summary}"
        "$base@$iconSizePx"
    }
    val cachedBitmap = remember(cacheKey, iconCache) { iconCache.get(cacheKey) }
    val decodedBitmap by produceState<ImageBitmap?>(
        initialValue = cachedBitmap,
        key1 = cacheKey,
        key2 = drawable,
    ) {
        val hit = iconCache.get(cacheKey)
        if (hit != null) {
            value = hit
            return@produceState
        }
        val decoded = withContext(Dispatchers.Default) {
            iconCache.get(cacheKey) ?: runCatching {
                val safeDrawable = drawable.constantState?.newDrawable()?.mutate() ?: drawable
                safeDrawable
                    .toBitmap(width = iconSizePx, height = iconSizePx, config = Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            }.getOrNull()?.also { bmp ->
                iconCache.put(cacheKey, bmp)
            }
        }
        value = decoded
    }

    val bitmap = decodedBitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(18.dp)
                .clip(ExternalProviderIconShape),
        )
    } else {
        Icon(
            painter = painterResource(R.drawable.ic_baseline_extension),
            contentDescription = null,
            tint = fallbackTint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 单个配置卡片「⋯」按钮的液态玻璃悬浮操作菜单（锚定到触发按钮，底部卡片自动向上翻转）：
 * - 按原有条件保留全部操作：更新（更新中置灰禁点）、编辑、复制、复制订阅链接、二维码分享与删除；
 * - 所有操作均先关闭悬浮菜单再触发后续动作，避免与删除二次确认框或二维码分享弹窗在 Layer 3 叠层。
 */
@Composable
internal fun ProfileItemMenuOverlay(
    profile: ProfileCardUiModel?,
    isUpdating: Boolean,
    anchorBounds: Rect?,
    onDismiss: () -> Unit,
    actions: ProfilesScreenActions,
) {
    val context = LocalContext.current
    val toastHostState = LocalLiquidToastHostState.current

    // 缓存最后一次非空配置，确保菜单关闭时的 150ms 退场淡出动画内容不突然消失
    var lastRenderedProfile by remember { mutableStateOf<ProfileCardUiModel?>(null) }
    var lastRenderedUpdating by remember { mutableStateOf(false) }
    if (profile != null) {
        lastRenderedProfile = profile
        lastRenderedUpdating = isUpdating
    }

    LiquidAnchoredMenuOverlay(
        expanded = profile != null,
        anchorBounds = anchorBounds,
        onDismiss = onDismiss,
    ) { dismiss ->
        val target = profile ?: lastRenderedProfile ?: return@LiquidAnchoredMenuOverlay
        val updating = if (profile != null) isUpdating else lastRenderedUpdating
        val subtitle = remember(context, target) { formatProfileSheetSubtitle(context, target) }
        val canCopySubscriptionUrl =
            (target.type == Profile.Type.Url || target.type == Profile.Type.External) &&
                target.source.isNotBlank()

        LiquidAnchoredMenuHeader(
            title = target.name,
            subtitle = subtitle,
        )
        LiquidAnchoredMenuDivider()

        if (target.canUpdate) {
            LiquidAnchoredMenuItem(
                text = stringResource(if (updating) R.string.profile_updating else R.string.update),
                enabled = !updating,
                leadingIcon = { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_update),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    actions.onUpdateProfile(target)
                },
            )
        }

        LiquidAnchoredMenuItem(
            text = stringResource(R.string.edit),
            leadingIcon = { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_edit),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                dismiss()
                actions.onEditProfile(target)
            },
        )

        if (target.canDuplicate) {
            LiquidAnchoredMenuItem(
                text = stringResource(R.string.duplicate),
                leadingIcon = { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_content_copy),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    actions.onDuplicateProfile(target)
                },
            )
        }

        if (canCopySubscriptionUrl) {
            LiquidAnchoredMenuItem(
                text = stringResource(R.string.copy_subscription_url),
                leadingIcon = { tint ->
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    val copied = runCatching {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText(target.name, target.source))
                        clipboard != null
                    }.getOrDefault(false)
                    if (copied) {
                        toastHostState.enqueue(context.getString(R.string.profile_url_copied))
                    }
                },
            )
        }

        if (target.canShareQrCode) {
            LiquidAnchoredMenuItem(
                text = stringResource(R.string.share_qr_code),
                leadingIcon = { tint ->
                    Icon(
                        painter = painterResource(R.drawable.baseline_qr_code_scanner),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    dismiss()
                    actions.onShareQrCode(target)
                },
            )
        }

        LiquidAnchoredMenuDivider()

        LiquidAnchoredMenuItem(
            text = stringResource(R.string.delete),
            danger = true,
            leadingIcon = { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_outline_delete),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                dismiss()
                actions.onDeleteProfile(target)
            },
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
