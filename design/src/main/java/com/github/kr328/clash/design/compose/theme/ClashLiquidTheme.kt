package com.github.kr328.clash.design.compose.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.model.AppAccent
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.DarkMode
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop

/**
 * Compose 不可变 iOS 26 液态玻璃色板（清透水晶内体 + 弧面镜面高光 + 双面菲涅尔反光边）。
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

        fun from(background: AppBackground, isNight: Boolean): LiquidGlassPalette {
            return when (background) {
                AppBackground.PureMinimal -> if (isNight) {
                    // 纯黑 AMOLED 暗夜烟熏液态玻璃：保真纯黑 OLED 观感 + 细腻银白玻璃高光边缘
                    LiquidGlassPalette(
                        fillTop = argb(232, 22, 29, 28),
                        fillMid = argb(238, 14, 19, 19),
                        fillBottom = argb(242, 18, 25, 24),
                        domeGlossTop = argb(38, 255, 255, 255),
                        ambientSpot = argb(28, 255, 255, 255),
                        causticMid = argb(22, 160, 210, 200),
                        causticBottom = argb(46, 255, 255, 255),
                        rimTop = argb(112, 255, 255, 255),
                        rimMid = argb(32, 180, 210, 205),
                        rimBottom = argb(82, 255, 255, 255),
                    )
                } else {
                    LiquidGlassPalette(
                        fillTop = argb(226, 250, 253, 252),
                        fillMid = argb(214, 242, 247, 246),
                        fillBottom = argb(228, 248, 251, 250),
                        domeGlossTop = argb(180, 255, 255, 255),
                        ambientSpot = argb(95, 255, 255, 255),
                        causticMid = argb(42, 160, 195, 190),
                        causticBottom = argb(140, 255, 255, 255),
                        rimTop = argb(255, 255, 255, 255),
                        rimMid = argb(126, 198, 214, 210),
                        rimBottom = argb(220, 255, 255, 255),
                    )
                }
                AppBackground.WarmPeach -> if (isNight) {
                    LiquidGlassPalette(
                        fillTop = argb(136, 62, 38, 29),
                        fillMid = argb(104, 42, 25, 20),
                        fillBottom = argb(132, 54, 33, 25),
                        domeGlossTop = argb(60, 255, 244, 236),
                        ambientSpot = argb(42, 255, 210, 184),
                        causticMid = argb(48, 244, 146, 101),
                        causticBottom = argb(66, 255, 238, 228),
                        rimTop = argb(150, 255, 244, 236),
                        rimMid = argb(44, 244, 146, 101),
                        rimBottom = argb(114, 255, 230, 216),
                    )
                } else {
                    LiquidGlassPalette(
                        fillTop = argb(154, 255, 251, 247),
                        fillMid = argb(112, 255, 242, 233),
                        fillBottom = argb(144, 255, 248, 242),
                        domeGlossTop = argb(188, 255, 255, 255),
                        ambientSpot = argb(118, 255, 255, 255),
                        causticMid = argb(48, 223, 98, 50),
                        causticBottom = argb(165, 255, 255, 255),
                        rimTop = argb(255, 255, 255, 255),
                        rimMid = argb(62, 236, 146, 104),
                        rimBottom = argb(228, 255, 252, 248),
                    )
                }
                AppBackground.OceanBreeze -> if (isNight) {
                    LiquidGlassPalette(
                        fillTop = argb(136, 25, 48, 72),
                        fillMid = argb(104, 16, 32, 50),
                        fillBottom = argb(132, 22, 42, 64),
                        domeGlossTop = argb(60, 236, 248, 255),
                        ambientSpot = argb(42, 125, 211, 252),
                        causticMid = argb(50, 56, 189, 248),
                        causticBottom = argb(66, 224, 242, 254),
                        rimTop = argb(150, 240, 249, 255),
                        rimMid = argb(44, 56, 189, 248),
                        rimBottom = argb(114, 210, 238, 255),
                    )
                } else {
                    LiquidGlassPalette(
                        fillTop = argb(154, 250, 254, 255),
                        fillMid = argb(112, 236, 247, 255),
                        fillBottom = argb(144, 246, 252, 255),
                        domeGlossTop = argb(188, 255, 255, 255),
                        ambientSpot = argb(118, 255, 255, 255),
                        causticMid = argb(48, 2, 132, 199),
                        causticBottom = argb(165, 255, 255, 255),
                        rimTop = argb(255, 255, 255, 255),
                        rimMid = argb(62, 56, 172, 235),
                        rimBottom = argb(228, 248, 253, 255),
                    )
                }
                AppBackground.TwilightLavender -> if (isNight) {
                    LiquidGlassPalette(
                        fillTop = argb(136, 48, 35, 76),
                        fillMid = argb(104, 31, 22, 52),
                        fillBottom = argb(132, 42, 30, 66),
                        domeGlossTop = argb(60, 245, 240, 255),
                        ambientSpot = argb(42, 196, 181, 253),
                        causticMid = argb(52, 167, 139, 250),
                        causticBottom = argb(66, 237, 233, 254),
                        rimTop = argb(150, 248, 244, 255),
                        rimMid = argb(46, 167, 139, 250),
                        rimBottom = argb(114, 230, 220, 255),
                    )
                } else {
                    LiquidGlassPalette(
                        fillTop = argb(154, 253, 250, 255),
                        fillMid = argb(112, 244, 238, 255),
                        fillBottom = argb(144, 250, 247, 255),
                        domeGlossTop = argb(188, 255, 255, 255),
                        ambientSpot = argb(118, 255, 255, 255),
                        causticMid = argb(48, 124, 58, 237),
                        causticBottom = argb(165, 255, 255, 255),
                        rimTop = argb(255, 255, 255, 255),
                        rimMid = argb(62, 162, 128, 244),
                        rimBottom = argb(228, 252, 249, 255),
                    )
                }
                AppBackground.SoftPaper -> if (isNight) {
                    LiquidGlassPalette(
                        fillTop = argb(150, 44, 39, 32),
                        fillMid = argb(122, 31, 28, 23),
                        fillBottom = argb(146, 39, 35, 29),
                        domeGlossTop = argb(52, 255, 250, 240),
                        ambientSpot = argb(34, 224, 202, 170),
                        causticMid = argb(42, 200, 172, 133),
                        causticBottom = argb(58, 255, 248, 236),
                        rimTop = argb(136, 255, 250, 240),
                        rimMid = argb(38, 200, 172, 133),
                        rimBottom = argb(98, 245, 236, 220),
                    )
                } else {
                    LiquidGlassPalette(
                        fillTop = argb(164, 255, 253, 248),
                        fillMid = argb(128, 250, 245, 235),
                        fillBottom = argb(156, 254, 250, 243),
                        domeGlossTop = argb(182, 255, 255, 255),
                        ambientSpot = argb(104, 255, 255, 255),
                        causticMid = argb(44, 125, 100, 67),
                        causticBottom = argb(156, 255, 255, 255),
                        rimTop = argb(255, 255, 255, 255),
                        rimMid = argb(66, 198, 180, 154),
                        rimBottom = argb(220, 255, 252, 246),
                    )
                }
                AppBackground.CustomImage -> if (isNight) {
                    LiquidGlassPalette(
                        fillTop = argb(132, 32, 42, 41),
                        fillMid = argb(98, 18, 26, 26),
                        fillBottom = argb(126, 26, 35, 34),
                        domeGlossTop = argb(66, 255, 255, 255),
                        ambientSpot = argb(46, 255, 255, 255),
                        causticMid = argb(46, 255, 255, 255),
                        causticBottom = argb(74, 255, 255, 255),
                        rimTop = argb(164, 255, 255, 255),
                        rimMid = argb(46, 255, 255, 255),
                        rimBottom = argb(124, 255, 255, 255),
                    )
                } else {
                    LiquidGlassPalette(
                        fillTop = argb(156, 255, 255, 255),
                        fillMid = argb(114, 246, 250, 249),
                        fillBottom = argb(146, 253, 255, 254),
                        domeGlossTop = argb(196, 255, 255, 255),
                        ambientSpot = argb(124, 255, 255, 255),
                        causticMid = argb(42, 255, 255, 255),
                        causticBottom = argb(176, 255, 255, 255),
                        rimTop = argb(255, 255, 255, 255),
                        rimMid = argb(64, 255, 255, 255),
                        rimBottom = argb(236, 255, 255, 255),
                    )
                }
                else -> if (isNight) {
                    // 薄荷晨雾暗夜液态玻璃
                    LiquidGlassPalette(
                        fillTop = argb(136, 24, 52, 48),
                        fillMid = argb(104, 15, 35, 33),
                        fillBottom = argb(132, 20, 45, 42),
                        domeGlossTop = argb(60, 232, 255, 250),
                        ambientSpot = argb(42, 94, 234, 212),
                        causticMid = argb(50, 20, 184, 166),
                        causticBottom = argb(66, 204, 251, 241),
                        rimTop = argb(150, 236, 255, 250),
                        rimMid = argb(44, 20, 184, 166),
                        rimBottom = argb(114, 198, 248, 240),
                    )
                } else {
                    // 薄荷晨雾浅色液态玻璃
                    LiquidGlassPalette(
                        fillTop = argb(154, 250, 255, 253),
                        fillMid = argb(112, 235, 252, 247),
                        fillBottom = argb(144, 246, 254, 251),
                        domeGlossTop = argb(188, 255, 255, 255),
                        ambientSpot = argb(118, 255, 255, 255),
                        causticMid = argb(48, 13, 148, 136),
                        causticBottom = argb(165, 255, 255, 255),
                        rimTop = argb(255, 255, 255, 255),
                        rimMid = argb(62, 56, 192, 174),
                        rimBottom = argb(228, 248, 255, 253),
                    )
                }
            }
        }
    }
}

/**
 * ClashMetaForAndroid 扩展语义配色（完整对应原 XML `themes.xml` 与 `colors.xml` 中的全部主题色及状态色）。
 */
@Immutable
data class ClashExtendedColors(
    val accent: AppAccent,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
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
)

@Immutable
private data class AccentTokenSet(
    val primary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val toastStroke: Color,
    val toastDot: Color,
    val toastAction: Color,
)

private fun resolveAccentTokens(accent: AppAccent, isNight: Boolean): AccentTokenSet {
    return when (accent) {
        AppAccent.Mint -> if (isNight) {
            AccentTokenSet(
                primary = Color(0xFF0F9D8F),
                primaryContainer = Color(0xFF133C38),
                onPrimaryContainer = Color(0xFF5EEAD4),
                heroStart = Color(0xFF0F766E),
                heroEnd = Color(0xFF0D9488),
                toastStroke = Color(0xFF2C5E56),
                toastDot = Color(0xFF5EEAD4),
                toastAction = Color(0xFF5EEAD4),
            )
        } else {
            AccentTokenSet(
                primary = Color(0xFF0D9488),
                primaryContainer = Color(0xFFCCFBF1),
                onPrimaryContainer = Color(0xFF0F766E),
                heroStart = Color(0xFF0D9488),
                heroEnd = Color(0xFF10B981),
                toastStroke = Color(0xFF99DDD0),
                toastDot = Color(0xFF0D9488),
                toastAction = Color(0xFF0D9488),
            )
        }
        AppAccent.Ocean -> if (isNight) {
            AccentTokenSet(
                primary = Color(0xFF38BDF8),
                primaryContainer = Color(0xFF12344D),
                onPrimaryContainer = Color(0xFF7DD3FC),
                heroStart = Color(0xFF0369A1),
                heroEnd = Color(0xFF0284C7),
                toastStroke = Color(0xFF255A82),
                toastDot = Color(0xFF7DD3FC),
                toastAction = Color(0xFF7DD3FC),
            )
        } else {
            AccentTokenSet(
                primary = Color(0xFF0284C7),
                primaryContainer = Color(0xFFD8EFFD),
                onPrimaryContainer = Color(0xFF0369A1),
                heroStart = Color(0xFF0284C7),
                heroEnd = Color(0xFF38BDF8),
                toastStroke = Color(0xFF93C5FD),
                toastDot = Color(0xFF0284C7),
                toastAction = Color(0xFF0284C7),
            )
        }
        AppAccent.Lavender -> if (isNight) {
            AccentTokenSet(
                primary = Color(0xFFA78BFA),
                primaryContainer = Color(0xFF2C1E4C),
                onPrimaryContainer = Color(0xFFDDD6FE),
                heroStart = Color(0xFF6D28D9),
                heroEnd = Color(0xFF7C3AED),
                toastStroke = Color(0xFF4F3B82),
                toastDot = Color(0xFFDDD6FE),
                toastAction = Color(0xFFDDD6FE),
            )
        } else {
            AccentTokenSet(
                primary = Color(0xFF7C3AED),
                primaryContainer = Color(0xFFECE3FE),
                onPrimaryContainer = Color(0xFF6D28D9),
                heroStart = Color(0xFF7C3AED),
                heroEnd = Color(0xFFA78BFA),
                toastStroke = Color(0xFFC4B5FD),
                toastDot = Color(0xFF7C3AED),
                toastAction = Color(0xFF7C3AED),
            )
        }
        AppAccent.Peach -> if (isNight) {
            AccentTokenSet(
                primary = Color(0xFFF49265),
                primaryContainer = Color(0xFF472518),
                onPrimaryContainer = Color(0xFFFDBFA3),
                heroStart = Color(0xFFB8471E),
                heroEnd = Color(0xFFD96436),
                toastStroke = Color(0xFF7A422B),
                toastDot = Color(0xFFFDBFA3),
                toastAction = Color(0xFFFDBFA3),
            )
        } else {
            AccentTokenSet(
                primary = Color(0xFFDF6232),
                primaryContainer = Color(0xFFFDE3D5),
                onPrimaryContainer = Color(0xFFB8471E),
                heroStart = Color(0xFFDF6232),
                heroEnd = Color(0xFFF59460),
                toastStroke = Color(0xFFF8BE9E),
                toastDot = Color(0xFFDF6232),
                toastAction = Color(0xFFDF6232),
            )
        }
        AppAccent.Rose -> if (isNight) {
            AccentTokenSet(
                primary = Color(0xFFF472B6),
                primaryContainer = Color(0xFF481D32),
                onPrimaryContainer = Color(0xFFFBCFE8),
                heroStart = Color(0xFFB2285A),
                heroEnd = Color(0xFFDB3E76),
                toastStroke = Color(0xFF7E3659),
                toastDot = Color(0xFFFBCFE8),
                toastAction = Color(0xFFFBCFE8),
            )
        } else {
            AccentTokenSet(
                primary = Color(0xFFDB3E76),
                primaryContainer = Color(0xFFFCE0EB),
                onPrimaryContainer = Color(0xFFB2285A),
                heroStart = Color(0xFFDB3E76),
                heroEnd = Color(0xFFF472B6),
                toastStroke = Color(0xFFF9A8D4),
                toastDot = Color(0xFFDB3E76),
                toastAction = Color(0xFFDB3E76),
            )
        }
        AppAccent.Sage -> if (isNight) {
            AccentTokenSet(
                primary = Color(0xFFC8AC85),
                primaryContainer = Color(0xFF382E22),
                onPrimaryContainer = Color(0xFFE7D5BC),
                heroStart = Color(0xFF6C5538),
                heroEnd = Color(0xFF8E724D),
                toastStroke = Color(0xFF61503A),
                toastDot = Color(0xFFE7D5BC),
                toastAction = Color(0xFFE7D5BC),
            )
        } else {
            AccentTokenSet(
                primary = Color(0xFF7D6443),
                primaryContainer = Color(0xFFECE2D2),
                onPrimaryContainer = Color(0xFF5B472E),
                heroStart = Color(0xFF7D6443),
                heroEnd = Color(0xFFA5865E),
                toastStroke = Color(0xFFD5C3A8),
                toastDot = Color(0xFF7D6443),
                toastAction = Color(0xFF7D6443),
            )
        }
        AppAccent.Slate -> if (isNight) {
            AccentTokenSet(
                primary = Color(0xFF94A3B8),
                primaryContainer = Color(0xFF253040),
                onPrimaryContainer = Color(0xFFCBD5E1),
                heroStart = Color(0xFF334155),
                heroEnd = Color(0xFF475569),
                toastStroke = Color(0xFF475569),
                toastDot = Color(0xFFCBD5E1),
                toastAction = Color(0xFFCBD5E1),
            )
        } else {
            AccentTokenSet(
                primary = Color(0xFF475569),
                primaryContainer = Color(0xFFE2E8F0),
                onPrimaryContainer = Color(0xFF334155),
                heroStart = Color(0xFF475569),
                heroEnd = Color(0xFF64748B),
                toastStroke = Color(0xFFCBD5E1),
                toastDot = Color(0xFF475569),
                toastAction = Color(0xFF475569),
            )
        }
    }
}

private fun buildExtendedColors(
    accent: AppAccent,
    background: AppBackground,
    isNight: Boolean,
): ClashExtendedColors {
    val tokens = resolveAccentTokens(accent, isNight)
    val isAmoled = isNight && background == AppBackground.PureMinimal
    return ClashExtendedColors(
        accent = accent,
        primary = tokens.primary,
        onPrimary = Color.White,
        primaryContainer = tokens.primaryContainer,
        onPrimaryContainer = tokens.onPrimaryContainer,
        heroStart = tokens.heroStart,
        heroEnd = tokens.heroEnd,
        windowBackground = when {
            isAmoled -> Color.Black
            isNight -> Color(0xFF0E1413)
            background == AppBackground.PureMinimal -> Color.White
            else -> Color(0xFFF4F7F6)
        },
        surface = when {
            isAmoled -> Color(0xFF0D1212)
            isNight -> Color(0xFF16201F)
            else -> Color.White
        },
        surfaceVariant = when {
            isAmoled -> Color(0xFF171E1D)
            isNight -> Color(0xFF1F2D2B)
            else -> Color(0xFFE8F0EE)
        },
        cardBorder = when {
            isAmoled -> Color(0xFF232C2B)
            isNight -> Color(0xFF283936)
            else -> Color(0xFFDCE6E4)
        },
        textPrimary = if (isNight) Color(0xFFE6F1EF) else Color(0xFF13201E),
        textSecondary = if (isNight) Color(0xFF8FA6A2) else Color(0xFF5B6E6A),
        stoppedSurface = if (isNight) Color(0xFF1E2C2A) else Color(0xFF526764),
        controlDisabled = if (isNight) Color(0xFF526663) else Color(0xFFCBD5D3),
        floatingNavBackground = if (isNight) Color(0xF5192624) else Color(0xF7FFFFFF),
        toastBackground = if (isNight) Color(0xF5182624) else Color(0xF7FFFFFF),
        toastStroke = tokens.toastStroke,
        toastDot = tokens.toastDot,
        toastText = if (isNight) Color(0xFFE6F1EF) else Color(0xFF13201E),
        toastAction = tokens.toastAction,
        delayFast = Color(0xFF10B981),
        delayMedium = Color(0xFFF59E0B),
        delaySlow = Color(0xFFEF4444),
        error = Color(0xFFDC2626),
        isAmoledPureBlack = isAmoled,
        isCustomVisual = background.isCustomVisual,
    )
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
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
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
 * 当前背景与日夜模式下的 iOS 26 液态玻璃色板。
 */
val LocalLiquidPalette: ProvidableCompositionLocal<LiquidGlassPalette> =
    staticCompositionLocalOf { LiquidGlassPalette.from(AppBackground.Default, false) }

/**
 * 当前页面实际生效的是否暗黑模式。
 */
val LocalIsNight: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { false }

/**
 * 当前页面实际生效的全局背景枚举。
 */
val LocalAppBackground: ProvidableCompositionLocal<AppBackground> =
    staticCompositionLocalOf { AppBackground.Default }

/**
 * 当前生效的莫奈联动主题强调色。
 */
val LocalAppAccent: ProvidableCompositionLocal<AppAccent> =
    staticCompositionLocalOf { AppAccent.Mint }

/**
 * 当前相册自定义背景图版本号，用于在图片重新裁剪后触发壁纸缓存刷新。
 */
val LocalBackgroundVersion: ProvidableCompositionLocal<Long> =
    staticCompositionLocalOf { 0L }

/**
 * ClashMetaForAndroid 扩展语义配色表。
 */
val LocalClashColors: ProvidableCompositionLocal<ClashExtendedColors> =
    staticCompositionLocalOf {
        buildExtendedColors(
            accent = AppAccent.Mint,
            background = AppBackground.Default,
            isNight = false,
        )
    }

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

    val background: AppBackground
        @Composable
        @ReadOnlyComposable
        get() = LocalAppBackground.current

    val accent: AppAccent
        @Composable
        @ReadOnlyComposable
        get() = LocalAppAccent.current

    val wallBackdrop: Backdrop
        @Composable
        @ReadOnlyComposable
        get() = LocalWallBackdrop.current

    val contentBackdrop: Backdrop
        @Composable
        @ReadOnlyComposable
        get() = LocalContentBackdrop.current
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
 * 根据背景枚举与自定义相册提取色解析对应的莫奈强调色（与 [AppBackgroundManager.getEffectiveAccent] 保持一致）。
 */
fun resolveEffectiveAccent(
    background: AppBackground,
    customImageAccent: AppAccent = AppAccent.Mint,
): AppAccent {
    return when (background) {
        AppBackground.Default,
        AppBackground.MintMist,
        AppBackground.PureMinimal -> AppAccent.Mint
        AppBackground.OceanBreeze -> AppAccent.Ocean
        AppBackground.TwilightLavender -> AppAccent.Lavender
        AppBackground.WarmPeach -> AppAccent.Peach
        AppBackground.SoftPaper -> AppAccent.Sage
        AppBackground.CustomImage -> customImageAccent
    }
}

/**
 * ClashMetaForAndroid 统一 Compose + iOS 26 液态玻璃主题包装器（纯参数版本，适合预览、测试或由 ViewModel 驱动）。
 */
@Composable
fun ClashLiquidTheme(
    darkMode: DarkMode = DarkMode.Auto,
    background: AppBackground = AppBackground.Default,
    accent: AppAccent = resolveEffectiveAccent(background),
    backgroundVersion: Long = 0L,
    glassRenderTier: GlassRenderTier = GlassRenderTier.Auto,
    wallBackdrop: Backdrop = LocalWallBackdrop.current,
    contentBackdrop: Backdrop = LocalContentBackdrop.current,
    typography: Typography = MaterialTheme.typography,
    content: @Composable () -> Unit,
) {
    val isNight = resolveIsNight(darkMode)
    val resolvedTier = remember(glassRenderTier) { glassRenderTier.resolve() }
    val liquidPalette = remember(background, isNight) {
        LiquidGlassPalette.from(background, isNight)
    }
    val extendedColors = remember(accent, background, isNight) {
        buildExtendedColors(accent = accent, background = background, isNight = isNight)
    }
    val materialColorScheme = remember(extendedColors, isNight) {
        buildMaterialColorScheme(colors = extendedColors, isNight = isNight)
    }

    CompositionLocalProvider(
        LocalWallBackdrop provides wallBackdrop,
        LocalContentBackdrop provides contentBackdrop,
        LocalGlassRenderTier provides resolvedTier,
        LocalLiquidPalette provides liquidPalette,
        LocalIsNight provides isNight,
        LocalAppBackground provides background,
        LocalAppAccent provides accent,
        LocalBackgroundVersion provides backgroundVersion,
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
 * 背景、莫奈强调色或液态玻璃渲染档位变更后立即触发重组刷新，无需重建 Activity。
 */
@Composable
fun ClashLiquidTheme(
    uiStore: UiStore,
    wallBackdrop: Backdrop = LocalWallBackdrop.current,
    contentBackdrop: Backdrop = LocalContentBackdrop.current,
    typography: Typography = MaterialTheme.typography,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current

    var darkMode by remember(uiStore) { mutableStateOf(uiStore.darkMode) }
    var background by remember(uiStore) {
        mutableStateOf(AppBackgroundManager.getEffectiveBackground(context, uiStore))
    }
    var accent by remember(uiStore) {
        mutableStateOf(AppBackgroundManager.getEffectiveAccent(context, uiStore))
    }
    var backgroundVersion by remember(uiStore) {
        mutableLongStateOf(uiStore.appBackgroundVersion)
    }
    var glassRenderTier by remember(uiStore) {
        mutableStateOf(uiStore.liquidGlassTier)
    }

    DisposableEffect(context, uiStore) {
        val listener: () -> Unit = {
            darkMode = uiStore.darkMode
            background = AppBackgroundManager.getEffectiveBackground(context, uiStore)
            accent = AppBackgroundManager.getEffectiveAccent(context, uiStore)
            backgroundVersion = uiStore.appBackgroundVersion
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
        background = background,
        accent = accent,
        backgroundVersion = backgroundVersion,
        glassRenderTier = glassRenderTier,
        wallBackdrop = wallBackdrop,
        contentBackdrop = contentBackdrop,
        typography = typography,
        content = content,
    )
}
