package com.github.kr328.clash.design.compose.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.content.ContextCompat
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop

/**
 * Compose 不可变高通透液态玻璃色板（清透水晶内体 + 弧面镜面高光 + 双面菲涅尔反光边）。
 */
@Immutable
data class LiquidGlassPalette(
    val fillTop: Color,
    val fillMid: Color,
    val fillBottom: Color,
    val domeGlossTop: Color,
    val ambientSpot: Color,
    val causticMid: Color,
    val causticBottom: Color,
    val rimTop: Color,
    val rimMid: Color,
    val rimBottom: Color,
) {
    companion object {
        private fun argb(alpha: Int, red: Int, green: Int, blue: Int): Color =
            Color(red = red, green = green, blue = blue, alpha = alpha)

        /**
         * 默认纯净无色高通透液态玻璃色板（浅色/暗夜自适应，不再按彩色主题染底）。
         */
        fun default(isNight: Boolean): LiquidGlassPalette {
            return if (isNight) {
                // 暗夜高通透暗晶玻璃：极低雾感 + 细腻冷银高光 + 极克制发丝级细边
                LiquidGlassPalette(
                    fillTop = argb(66, 46, 54, 68),
                    fillMid = argb(34, 22, 27, 36),
                    fillBottom = argb(58, 36, 43, 55),
                    domeGlossTop = argb(40, 255, 255, 255),
                    ambientSpot = argb(24, 241, 245, 249),
                    causticMid = argb(20, 203, 213, 225),
                    causticBottom = argb(36, 255, 255, 255),
                    rimTop = argb(92, 255, 255, 255),
                    rimMid = argb(38, 203, 213, 225),
                    rimBottom = argb(68, 241, 245, 249),
                )
            } else {
                // 浅色高通透冰晶玻璃：克制极细的半透明银白玻璃边，彻底告别显眼粗白框
                LiquidGlassPalette(
                    fillTop = argb(76, 255, 255, 255),
                    fillMid = argb(34, 248, 250, 253),
                    fillBottom = argb(64, 252, 254, 255),
                    domeGlossTop = argb(64, 255, 255, 255),
                    ambientSpot = argb(34, 255, 255, 255),
                    causticMid = argb(20, 148, 163, 184),
                    causticBottom = argb(44, 255, 255, 255),
                    rimTop = argb(128, 255, 255, 255),
                    rimMid = argb(56, 148, 163, 184),
                    rimBottom = argb(98, 255, 255, 255),
                )
            }
        }

        /**
         * 用于“运行中大卡”等高亮激活态的提亮冰晶玻璃色板（无彩色染底，靠通透明暗层次与细腻亮边区分状态）。
         */
        fun clearHighlight(isNight: Boolean): LiquidGlassPalette {
            return if (isNight) {
                LiquidGlassPalette(
                    fillTop = argb(82, 241, 245, 249),
                    fillMid = argb(46, 148, 163, 184),
                    fillBottom = argb(70, 226, 232, 240),
                    domeGlossTop = argb(64, 255, 255, 255),
                    ambientSpot = argb(46, 255, 255, 255),
                    causticMid = argb(36, 226, 232, 240),
                    causticBottom = argb(62, 255, 255, 255),
                    rimTop = argb(128, 255, 255, 255),
                    rimMid = argb(58, 203, 213, 225),
                    rimBottom = argb(96, 255, 255, 255),
                )
            } else {
                LiquidGlassPalette(
                    fillTop = argb(168, 255, 255, 255),
                    fillMid = argb(104, 232, 239, 249),
                    fillBottom = argb(148, 250, 252, 255),
                    domeGlossTop = argb(96, 255, 255, 255),
                    ambientSpot = argb(64, 255, 255, 255),
                    causticMid = argb(34, 100, 116, 139),
                    causticBottom = argb(78, 255, 255, 255),
                    rimTop = argb(156, 255, 255, 255),
                    rimMid = argb(76, 100, 116, 139),
                    rimBottom = argb(126, 255, 255, 255),
                )
            }
        }
    }
}

/**
 * ClashMetaForAndroid 统一默认中性语义配色（全应用仅使用纯净默认配色，不再支持彩色主题或莫奈变色）。
 */
@Immutable
data class ClashExtendedColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color,
    val windowBackground: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val stoppedSurface: Color,
    val controlDisabled: Color,
    val floatingNavBackground: Color,
    val toastBackground: Color,
    val toastStroke: Color,
    val toastDot: Color,
    val toastText: Color,
    val toastAction: Color,
    val delayFast: Color,
    val delayMedium: Color,
    val delaySlow: Color,
    val error: Color,
    val isAmoledPureBlack: Boolean,
    val isCustomVisual: Boolean,
    val isClearLiquidDefault: Boolean,
)

/**
 * 构建全应用唯一的默认纯净无色中性语义配色（适配高通透液态玻璃与清晰日夜对比度）。
 */
private fun buildDefaultColors(isNight: Boolean): ClashExtendedColors {
    return if (isNight) {
        ClashExtendedColors(
            primary = Color(0xFFE2E8F0),
            onPrimary = Color(0xFF0F172A),
            primaryContainer = Color(0xFF283243),
            onPrimaryContainer = Color(0xFFF8FAFC),
            heroStart = Color(0xFF2E3849),
            heroEnd = Color(0xFF3F4B5E),
            onHero = Color.White,
            windowBackground = Color(0xFF0B0E14),
            surface = Color(0xFF151922),
            surfaceVariant = Color(0xFF1E2430),
            cardBorder = Color(0xFF2B3342),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF8B98AB),
            stoppedSurface = Color(0xFF232A36),
            controlDisabled = Color(0xFF4B5563),
            floatingNavBackground = Color(0xF0151922),
            toastBackground = Color(0xF0151922),
            toastStroke = Color(0xFF475569),
            toastDot = Color(0xFFE2E8F0),
            toastText = Color(0xFFF1F5F9),
            toastAction = Color(0xFFE2E8F0),
            delayFast = Color(0xFF10B981),
            delayMedium = Color(0xFFF59E0B),
            delaySlow = Color(0xFFEF4444),
            // 暗夜模式错误与危险提示使用高对比亮红（对比度 > 6.5:1），确保深底与暗晶玻璃上清晰易读
            error = Color(0xFFF87171),
            isAmoledPureBlack = false,
            isCustomVisual = true,
            isClearLiquidDefault = true,
        )
    } else {
        ClashExtendedColors(
            primary = Color(0xFF1E293B),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE2E8F0),
            onPrimaryContainer = Color(0xFF1E293B),
            heroStart = Color(0xFF334155),
            heroEnd = Color(0xFF475569),
            onHero = Color.White,
            windowBackground = Color(0xFFEEF1F5),
            surface = Color.White,
            surfaceVariant = Color(0xFFE6EAF0),
            cardBorder = Color(0xFFD5DCE4),
            textPrimary = Color(0xFF111827),
            textSecondary = Color(0xFF5A6577),
            stoppedSurface = Color(0xFF64748B),
            controlDisabled = Color(0xFFCBD2DC),
            floatingNavBackground = Color(0xF5FFFFFF),
            toastBackground = Color(0xF5FFFFFF),
            toastStroke = Color(0xFFCBD5E1),
            toastDot = Color(0xFF334155),
            toastText = Color(0xFF111827),
            toastAction = Color(0xFF1E293B),
            // 日间模式延迟与日志级别使用深色高对比语义变体（浅底对比度均 >= 4.9:1），避免琥珀/浅绿发虚难认
            delayFast = Color(0xFF047857),
            delayMedium = Color(0xFFB45309),
            delaySlow = Color(0xFFB91C1C),
            error = Color(0xFFDC2626),
            isAmoledPureBlack = false,
            isCustomVisual = true,
            isClearLiquidDefault = true,
        )
    }
}

private fun buildMaterialColorScheme(
    colors: ClashExtendedColors,
    isNight: Boolean,
): ColorScheme {
    return if (isNight) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primaryContainer,
            onPrimaryContainer = colors.onPrimaryContainer,
            secondary = colors.primary,
            onSecondary = colors.onPrimary,
            secondaryContainer = colors.primaryContainer,
            onSecondaryContainer = colors.onPrimaryContainer,
            background = colors.windowBackground,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceVariant,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.cardBorder,
            outlineVariant = colors.cardBorder.copy(alpha = 0.65f),
            error = colors.error,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primaryContainer,
            onPrimaryContainer = colors.onPrimaryContainer,
            secondary = colors.primary,
            onSecondary = colors.onPrimary,
            secondaryContainer = colors.primaryContainer,
            onSecondaryContainer = colors.onPrimaryContainer,
            background = colors.windowBackground,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceVariant,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.cardBorder,
            outlineVariant = colors.cardBorder.copy(alpha = 0.7f),
            error = colors.error,
            onError = Color.White,
        )
    }
}

private val ClashLiquidShapes = Shapes(
    extraSmall = ContinuousRoundedCornerShape(10.dp),
    small = ContinuousRoundedCornerShape(14.dp),
    medium = ContinuousRoundedCornerShape(18.dp),
    large = ContinuousRoundedCornerShape(22.dp),
    extraLarge = ContinuousRoundedCornerShape(28.dp),
)

/**
 * 全局壁纸层（Layer 0）Backdrop 采样源。
 */
val LocalWallBackdrop: ProvidableCompositionLocal<Backdrop> =
    compositionLocalOf { emptyBackdrop() }

/**
 * 全局导航内容层（Layer 0 + Layer 1）Backdrop 采样源，供底栏/顶栏/Toast/弹窗实时折射采样。
 */
val LocalContentBackdrop: ProvidableCompositionLocal<Backdrop> =
    compositionLocalOf { emptyBackdrop() }

/**
 * 当前设备运行期实际生效的液态玻璃渲染档位（已完成 [GlassRenderTier.resolve] 降级校准）。
 */
val LocalGlassRenderTier: ProvidableCompositionLocal<GlassRenderTier> =
    staticCompositionLocalOf { GlassRenderTier.Auto.resolve() }

/**
 * 当前日夜模式下的默认高通透液态玻璃色板。
 */
val LocalLiquidPalette: ProvidableCompositionLocal<LiquidGlassPalette> =
    staticCompositionLocalOf { LiquidGlassPalette.default(false) }

/**
 * 当前页面实际生效的是否暗黑模式。
 */
val LocalIsNight: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { false }

/**
 * ClashMetaForAndroid 扩展语义配色表。
 */
val LocalClashColors: ProvidableCompositionLocal<ClashExtendedColors> =
    staticCompositionLocalOf { buildDefaultColors(isNight = false) }

/**
 * 便捷访问当前主题上下文中的扩展语义色、液态玻璃色板、渲染档位与 Backdrop 采样源。
 */
object ClashLiquidTheme {
    val colors: ClashExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalClashColors.current

    val palette: LiquidGlassPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalLiquidPalette.current

    val glassTier: GlassRenderTier
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassRenderTier.current

    val isNight: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalIsNight.current

    val wallBackdrop: Backdrop
        @Composable
        @ReadOnlyComposable
        get() = LocalWallBackdrop.current

    val contentBackdrop: Backdrop
        @Composable
        @ReadOnlyComposable
        get() = LocalContentBackdrop.current

    /**
     * 当前是否启用了高通透无色液态玻璃高亮态（未选 GlassRenderTier.Off），
     * 用于将高亮/选中态（运行中大卡、选中节点、活跃液滴等）统一渲染为无色冰晶玻璃。
     */
    val isClearGlassHighlight: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassRenderTier.current != GlassRenderTier.Off
}

/**
 * 判断 [DarkMode] 在当前系统深浅色配置下是否解析为暗黑模式。
 */
@Composable
fun resolveIsNight(darkMode: DarkMode): Boolean {
    return when (darkMode) {
        DarkMode.Auto -> isSystemInDarkTheme()
        DarkMode.ForceLight -> false
        DarkMode.ForceDark -> true
    }
}

/**
 * ClashMetaForAndroid 统一 Compose 高通透液态玻璃主题包装器（纯参数版本，适合预览、测试或由 ViewModel 驱动）。
 */
@Composable
fun ClashLiquidTheme(
    darkMode: DarkMode = DarkMode.Auto,
    glassRenderTier: GlassRenderTier = GlassRenderTier.Auto,
    wallBackdrop: Backdrop = LocalWallBackdrop.current,
    contentBackdrop: Backdrop = LocalContentBackdrop.current,
    typography: Typography = MaterialTheme.typography,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isNight = resolveIsNight(darkMode)
    // 监听系统省电模式变化，确保 Auto 档位在省电模式开关切换时即时响应降级/恢复
    var isPowerSaveMode by remember(context) {
        mutableStateOf(GlassRenderTier.isPowerSaveMode(context))
    }
    val isLowRamDevice = remember(context) {
        GlassRenderTier.isLowRamDevice(context)
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    isPowerSaveMode = GlassRenderTier.isPowerSaveMode(context)
                }
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        val registered = runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.isSuccess
        onDispose {
            if (registered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    val resolvedTier = remember(glassRenderTier, isPowerSaveMode, isLowRamDevice) {
        glassRenderTier.resolve(
            isPowerSaveMode = isPowerSaveMode,
            isLowRamDevice = isLowRamDevice,
        )
    }
    val liquidPalette = remember(isNight) { LiquidGlassPalette.default(isNight) }
    val extendedColors = remember(isNight) { buildDefaultColors(isNight = isNight) }
    val materialColorScheme = remember(extendedColors, isNight) {
        buildMaterialColorScheme(colors = extendedColors, isNight = isNight)
    }

    CompositionLocalProvider(
        LocalWallBackdrop provides wallBackdrop,
        LocalContentBackdrop provides contentBackdrop,
        LocalGlassRenderTier provides resolvedTier,
        LocalLiquidPalette provides liquidPalette,
        LocalIsNight provides isNight,
        LocalClashColors provides extendedColors,
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            shapes = ClashLiquidShapes,
            typography = typography,
            content = content,
        )
    }
}

/**
 * 直接绑定 [UiStore] 与 [AppBackgroundManager] 的响应式主题包装器：
 * 暗黑模式或液态玻璃渲染档位变更后立即触发重组刷新，无需重建 Activity。
 */
@Composable
fun ClashLiquidTheme(
    uiStore: UiStore,
    wallBackdrop: Backdrop = LocalWallBackdrop.current,
    contentBackdrop: Backdrop = LocalContentBackdrop.current,
    typography: Typography = MaterialTheme.typography,
    content: @Composable () -> Unit,
) {
    var darkMode by remember(uiStore) { mutableStateOf(uiStore.darkMode) }
    var glassRenderTier by remember(uiStore) {
        mutableStateOf(uiStore.liquidGlassTier)
    }

    DisposableEffect(uiStore) {
        val listener: () -> Unit = {
            darkMode = uiStore.darkMode
            glassRenderTier = uiStore.liquidGlassTier
        }
        AppBackgroundManager.addListener(listener)
        listener()
        onDispose {
            AppBackgroundManager.removeListener(listener)
        }
    }

    ClashLiquidTheme(
        darkMode = darkMode,
        glassRenderTier = glassRenderTier,
        wallBackdrop = wallBackdrop,
        contentBackdrop = contentBackdrop,
        typography = typography,
        content = content,
    )
}
