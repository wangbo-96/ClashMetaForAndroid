package com.github.kr328.clash.design.compose.screen.background

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.dialog.findActivity
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme

/**
 * 可复用的 Compose “调整背景画面” 全屏裁剪页入口（供 [com.github.kr328.clash.design.BackgroundCropDesign]
 * 与 Phase 6 `NavHost` 直接调用）：
 * - 固定不透明 `#0B0E0E` 画布，并自动在挂载期间将状态栏与导航栏图标切换为亮色（白色）以保证暗底清晰可见；
 * - 实时测量顶部与底部栏高度同步至 [ImageCropState.updateInsets]，防止裁剪框被按钮遮挡。
 */
@Composable
fun BackgroundCropScreen(
    cropState: ImageCropState,
    saving: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val context = LocalContext.current
    val view = LocalView.current

    var topBarHeightPx by remember { mutableFloatStateOf(0f) }
    var bottomBarHeightPx by remember { mutableFloatStateOf(0f) }

    // 深色不透明全屏画布期间强制白色系统栏图标，退出时恢复原状态（兼容单 Activity NavHost）
    DisposableEffect(context, view) {
        val window = context.findActivity()?.window
        val controller = if (window != null) {
            WindowCompat.getInsetsController(window, view)
        } else {
            null
        }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        if (controller != null) {
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (controller != null) {
                if (prevLightStatus != null) {
                    controller.isAppearanceLightStatusBars = prevLightStatus
                }
                if (prevLightNav != null) {
                    controller.isAppearanceLightNavigationBars = prevLightNav
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CropCanvasBackground),
    ) {
        ImageCropCanvas(
            state = cropState,
            gesturesEnabled = !saving,
            modifier = Modifier.fillMaxSize(),
        )

        // 顶部返回与标题栏
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    val h = size.height.toFloat()
                    if (h > 0f) {
                        topBarHeightPx = h
                        cropState.updateInsets(topBarHeightPx, bottomBarHeightPx)
                    }
                }
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(start = 8.dp, top = 6.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .graphicsLayer { alpha = if (saving) 0.45f else 1f }
                    .focusable(enabled = !saving)
                    .clickable(
                        enabled = !saving,
                        role = Role.Button,
                        onClick = onCancel,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cancel),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = stringResource(R.string.crop_background),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        // 底部提示与取消/确定胶囊按钮栏
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    val h = size.height.toFloat()
                    if (h > 0f) {
                        bottomBarHeightPx = h
                        cropState.updateInsets(topBarHeightPx, bottomBarHeightPx)
                    }
                }
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.crop_background_hint),
                color = Color(0xD9FFFFFF),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 取消半透明玻璃胶囊按钮
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .graphicsLayer { alpha = if (saving) 0.5f else 1f }
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0x33FFFFFF))
                        .border(width = 1.dp, color = Color(0x4DFFFFFF), shape = RoundedCornerShape(24.dp))
                        .focusable(enabled = !saving)
                        .clickable(
                            enabled = !saving,
                            role = Role.Button,
                            onClick = onCancel,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 确定主题色胶囊按钮（保存中展示进度圈与提示文案）
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .graphicsLayer { alpha = if (saving) 0.78f else 1f }
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.primary)
                        .focusable(enabled = !saving)
                        .clickable(
                            enabled = !saving,
                            role = Role.Button,
                            onClick = onConfirm,
                        )
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(
                            if (saving) R.string.crop_background_saving else R.string.crop_background_confirm
                        ),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
