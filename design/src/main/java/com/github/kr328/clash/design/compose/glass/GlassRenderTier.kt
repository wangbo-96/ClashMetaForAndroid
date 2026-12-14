package com.github.kr328.clash.design.compose.glass

import android.os.Build

/**
 * 液态玻璃渲染档位（兼作用户持久化偏好项与运行期实际生效档位）：
 * - [Auto]：按设备 API 级别自动选择最优档位（API 33+ 完整 AGSL 折射、API 31–32 硬件模糊、API 24–30 柔光磨砂）；
 * - [FullRefraction]：Android 13+ 完整 AGSL `vibrancy + blur + lens` 实时折射与高光；
 * - [LightBlur]：Android 12+ 硬件 `RenderEffect` 模糊 + 弧面高光与菲涅尔描边（不启用 AGSL 透镜）；
 * - [FrostedFallback]：纯绘制磨砂玻璃 + 双面菲涅尔反光描边（全版本可用、低功耗）；
 * - [Off]：关闭液态玻璃透明折射，仅使用纯色卡片与细描边，适合极致省电或无障碍高对比需求。
 */
enum class GlassRenderTier {
    Auto,
    FullRefraction,
    LightBlur,
    FrostedFallback,
    Off;

    /**
     * 将用户选择的档位结合当前设备 Android API 版本解析为运行期真正可执行的档位，
     * 保证低版本设备不会触发不支持的 `RenderEffect` / AGSL `RuntimeShader` 路径。
     */
    fun resolve(sdkInt: Int = Build.VERSION.SDK_INT): GlassRenderTier {
        return when (this) {
            Auto -> when {
                sdkInt >= Build.VERSION_CODES.TIRAMISU -> FullRefraction
                sdkInt >= Build.VERSION_CODES.S -> LightBlur
                else -> FrostedFallback
            }
            FullRefraction -> when {
                sdkInt >= Build.VERSION_CODES.TIRAMISU -> FullRefraction
                sdkInt >= Build.VERSION_CODES.S -> LightBlur
                else -> FrostedFallback
            }
            LightBlur -> when {
                sdkInt >= Build.VERSION_CODES.S -> LightBlur
                else -> FrostedFallback
            }
            FrostedFallback -> FrostedFallback
            Off -> Off
        }
    }

    /**
     * 当前（已解析）档位是否启用硬件实时 `drawBackdrop` 模糊采样。
     */
    val usesRealtimeBackdrop: Boolean
        get() = this == FullRefraction || this == LightBlur

    /**
     * 当前（已解析）档位是否启用 AGSL 透镜折射着色器（Android 13+）。
     */
    val usesLensRefraction: Boolean
        get() = this == FullRefraction
}
